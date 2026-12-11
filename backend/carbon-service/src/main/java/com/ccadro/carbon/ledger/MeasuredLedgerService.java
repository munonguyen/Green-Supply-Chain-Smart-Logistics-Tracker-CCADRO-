package com.ccadro.carbon.ledger;

import static com.ccadro.carbon.ledger.LedgerMath.require;

import com.ccadro.carbon.dto.response.EmissionCalculationResponse;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Evidence-backed accounting, not certification or an accuracy claim. */
@Service
@Transactional(readOnly = true)
public class MeasuredLedgerService {
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;

  public MeasuredLedgerService(JdbcTemplate jdbc, ObjectMapper json) {
    this.jdbc = jdbc;
    this.json = json.copy().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
  }

  @Transactional
  public Map<String, Object> submitFactor(LedgerDtos.Factor factor, String actor, String scope) {
    auditRole(scope);
    actor(actor);
    validateFactor(factor);
    return submit("FACTOR", null, factor, actor);
  }

  @Transactional
  public Map<String, Object> submitOperations(
      UUID tripId, LedgerDtos.Operations operations, String actor, String scope) {
    sourceRole(scope);
    actor(actor);
    var trip = trip(tripId, true);
    completed(trip);
    interval(trip, operations.from(), operations.to());
    LedgerMath.validateLegs(operations, gpsKm(trip));
    return submit("OPERATIONS", tripId, operations, actor);
  }

  @Transactional
  public Map<String, Object> submitElectricity(
      UUID tripId, LedgerDtos.Electricity electricity, String actor, String scope) {
    sourceRole(scope);
    actor(actor);
    var trip = trip(tripId, true);
    completed(trip);
    interval(trip, electricity.from(), electricity.to());
    require(
        "ELECTRIC".equals(vehicleFuel(trip)),
        "Electricity-only accounting requires an ELECTRIC vehicle; hybrids require a separate"
            + " method");
    require(
        electricity.counterStartKwh() != null
            && electricity.counterEndKwh() != null
            && electricity.counterStartKwh().signum() >= 0
            && electricity.counterEndKwh().compareTo(electricity.counterStartKwh()) >= 0,
        "Electricity counter must increase without resets; charging purchases/SOC are not"
            + " consumption");
    require(
        electricity.calibrationValidFrom() != null
            && !electricity.calibrationValidFrom().isAfter(electricity.from())
            && electricity.calibrationValidTo() != null
            && !electricity.calibrationValidTo().isBefore(electricity.to()),
        "Meter calibration must cover the interval");
    return submit("ELECTRICITY", tripId, electricity, actor);
  }

  private Map<String, Object> submit(String kind, UUID tripId, Object definition, String actor) {
    UUID id = UUID.randomUUID();
    String content = encode(definition);
    jdbc.update(
        "INSERT INTO"
            + " carbon_evidence_revision(id,kind,trip_id,definition_json,content_hash,submitted_by)"
            + " VALUES(?,?,?,?,?,?)",
        id,
        kind,
        tripId,
        content,
        sha(content),
        actor);
    audit(id, "CARBON_EVIDENCE_SUBMITTED", actor);
    return evidence(id, false);
  }

  @Transactional
  public Map<String, Object> review(
      UUID id, LedgerDtos.Review request, String actor, String scope) {
    auditRole(scope);
    actor(actor);
    var initial = evidence(id, false);
    if (initial.get("trip_id") != null)
      trip(UUID.fromString(initial.get("trip_id").toString()), true);
    var row = evidence(id, true);
    require("SUBMITTED".equals(row.get("status")), "Only submitted evidence can be reviewed");
    require(
        !actor.equalsIgnoreCase(row.get("submitted_by").toString()),
        "Independent reviewer required");
    if (request.approve() && row.get("trip_id") != null) {
      jdbc.update(
          "UPDATE carbon_evidence_revision SET status='SUPERSEDED' WHERE trip_id=? AND kind=? AND"
              + " status='APPROVED'",
          row.get("trip_id"),
          row.get("kind"));
    }
    jdbc.update(
        "UPDATE carbon_evidence_revision SET"
            + " status=?,reviewed_by=?,review_reference=?,reviewed_at=CURRENT_TIMESTAMP(6) WHERE"
            + " id=?",
        request.approve() ? "APPROVED" : "REJECTED",
        actor,
        request.evidenceReference(),
        id);
    audit(id, request.approve() ? "CARBON_EVIDENCE_APPROVED" : "CARBON_EVIDENCE_REJECTED", actor);
    return evidence(id, false);
  }

  @Transactional
  public Map<String, Object> withdraw(UUID id, String actor, String scope) {
    auditRole(scope);
    actor(actor);
    var initial = evidence(id, false);
    if (initial.get("trip_id") != null)
      trip(UUID.fromString(initial.get("trip_id").toString()), true);
    var row = evidence(id, true);
    require("APPROVED".equals(row.get("status")), "Only approved evidence can be withdrawn");
    jdbc.update("UPDATE carbon_evidence_revision SET status='WITHDRAWN' WHERE id=?", id);
    audit(id, "CARBON_EVIDENCE_WITHDRAWN", actor);
    return evidence(id, false);
  }

  public Map<String, Object> viewEvidence(UUID id, String scope) {
    readRole(scope);
    return evidence(id, false);
  }

  public List<Map<String, Object>> listEvidence(UUID tripId, String scope) {
    readRole(scope);
    return jdbc.queryForList(
        "SELECT * FROM carbon_evidence_revision WHERE trip_id=? OR kind='FACTOR' ORDER BY"
            + " created_at DESC,id DESC LIMIT 200",
        tripId);
  }

  @Transactional
  public Map<String, Object> publish(
      UUID tripId, LedgerDtos.Publish request, String actor, String scope) {
    auditRole(scope);
    actor(actor);
    var trip = trip(tripId, true);
    completed(trip);
    // Serialize intervals across trips on the same physical vehicle as well as within one trip.
    one("SELECT id FROM vehicle WHERE id=? AND NOT is_deleted FOR UPDATE", trip.get("vehicle_id"));
    require(
        request.expectedVersion() != null && request.expectedVersion() >= 0,
        "Expected version is required");
    var opsRow = approved(request.operationsId(), "OPERATIONS", tripId, true);
    var ops = decode(opsRow.get("definition_json"), LedgerDtos.Operations.class);
    interval(trip, ops.from(), ops.to());
    var emptyKm = LedgerMath.validateLegs(ops, gpsKm(trip));
    require(
        (request.fuelObservationId() == null) != (request.electricityObservationId() == null),
        "Choose exactly one reconciled fuel or electricity observation");
    var snapshot = new TreeMap<String, Object>();
    snapshot.put("method", LedgerMath.METHOD);
    snapshot.put("request", requestWithoutVersion(request));
    snapshot.put("trip", tripScope(trip));
    snapshot.put("operations", opsRow);
    String fuel = vehicleFuel(trip);
    snapshot.put("vehicleFuel", fuel);
    List<LedgerMath.Amounts> amounts = new ArrayList<>();
    List<Map<String, Object>> components = new ArrayList<>();
    List<String> factorIds = new ArrayList<>();
    if (request.fuelObservationId() != null) {
      require(
          Set.of("DIESEL", "GASOLINE").contains(fuel),
          "Fuel-only accounting supports verified diesel/gasoline consumption");
      var observation =
          one(
              "SELECT o.*,p.parameters_json,p.vehicle_id FROM trip_energy_observation o JOIN"
                  + " vehicle_energy_profile p ON p.id=o.profile_id WHERE o.id=? FOR SHARE",
              request.fuelObservationId());
      require(
          "APPROVED".equals(observation.get("status"))
              && tripId.toString().equals(observation.get("trip_id"))
              && trip.get("vehicle_id").equals(observation.get("vehicle_id")),
          "Approved observation must belong to this trip and vehicle");
      require(
          fuel.equals(tree(observation.get("parameters_json")).path("fuelType").asText()),
          "Observation profile fuel does not match the vehicle");
      sameInterval(
          ops, instant(observation.get("measured_from")), instant(observation.get("measured_to")));
      snapshot.put("fuelObservation", observation);
      addComponent(
          "MAIN",
          decimal(observation.get("actual_main_liters")),
          request.mainFactorId(),
          fuel,
          "LITER",
          "TANK_CONSUMED",
          request,
          ops,
          snapshot,
          amounts,
          components,
          factorIds);
      var auxiliary =
          observation.get("actual_auxiliary_liters") == null
              ? null
              : decimal(observation.get("actual_auxiliary_liters"));
      switch (request.auxiliaryCoverage()) {
        case "NONE_DECLARED" -> {
          require(
              auxiliary == null || auxiliary.signum() == 0,
              "Auxiliary energy exists; declare how it is covered");
          require(
              request.auxiliaryFactorId() == null,
              "No auxiliary factor allowed without a separate measurement");
        }
        case "INCLUDED_IN_MAIN" ->
            require(
                request.auxiliaryFactorId() == null,
                "Auxiliary submeter is already in main energy; adding it would double count");
        case "SEPARATELY_METERED" -> {
          require(
              auxiliary != null
                  && request.auxiliaryFactorId() != null
                  && request.auxiliaryFuelType() != null
                  && request.auxiliaryFuelBlend() != null,
              "Separate auxiliary measurement, fuel and factor are required");
          addComponent(
              "AUXILIARY",
              auxiliary,
              request.auxiliaryFactorId(),
              request.auxiliaryFuelType(),
              "LITER",
              "TANK_CONSUMED",
              request,
              ops,
              snapshot,
              amounts,
              components,
              factorIds);
        }
        default ->
            throw new IllegalArgumentException(
                "Unknown auxiliary coverage; cannot account for the whole interval");
      }
    } else {
      require("ELECTRIC".equals(fuel), "Electricity-only accounting requires an ELECTRIC vehicle");
      require(
          Set.of("NONE_DECLARED", "INCLUDED_IN_MAIN").contains(request.auxiliaryCoverage())
              && request.auxiliaryFactorId() == null,
          "Electricity interval must include all declared electrical auxiliaries; separate/hybrid"
              + " sources are unsupported");
      var row = approved(request.electricityObservationId(), "ELECTRICITY", tripId, true);
      var electricity = decode(row.get("definition_json"), LedgerDtos.Electricity.class);
      sameInterval(ops, electricity.from(), electricity.to());
      snapshot.put("electricityObservation", row);
      addComponent(
          "ELECTRICITY",
          electricity.counterEndKwh().subtract(electricity.counterStartKwh()),
          request.mainFactorId(),
          fuel,
          "KWH",
          "ONBOARD_NET_CONSUMED_ELECTRICITY",
          request,
          ops,
          snapshot,
          amounts,
          components,
          factorIds);
    }
    // A vehicle's same measured interval cannot be billed to two trips.
    Integer overlaps =
        jdbc.queryForObject(
            "SELECT COUNT(*) FROM carbon_current_ledger c JOIN trip t ON t.id=c.trip_id WHERE"
                + " t.vehicle_id=? AND t.id<>? AND t.start_time<? AND t.end_time>?",
            Integer.class,
            trip.get("vehicle_id"),
            tripId,
            Timestamp.from(ops.to()),
            Timestamp.from(ops.from()));
    require(
        overlaps != null && overlaps == 0,
        "Overlapping accounted trip for this vehicle; reconcile operational intervals first");
    snapshot.put("factorIds", factorIds);
    String input = encode(snapshot), hash = sha(input);
    var duplicate =
        jdbc.queryForList(
            "SELECT id FROM carbon_ledger_run WHERE trip_id=? AND dataset_hash=?", tripId, hash);
    if (!duplicate.isEmpty()) return run(UUID.fromString(duplicate.get(0).get("id").toString()));
    var previous =
        jdbc.queryForList(
            "SELECT r.id,r.version FROM carbon_current_ledger c JOIN carbon_ledger_run r ON"
                + " r.id=c.run_id WHERE c.trip_id=?",
            tripId);
    long version = previous.isEmpty() ? 0 : ((Number) previous.get(0).get("version")).longValue();
    if (request.expectedVersion() != version)
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Ledger changed; reload the current version");
    var total = LedgerMath.sum(amounts);
    var output = new TreeMap<String, Object>();
    output.put("method", LedgerMath.METHOD);
    output.put("amounts", total);
    output.put("components", components);
    output.put("accountingBoundary", total.wtwCo2eKg() != null ? "WTW" : "PARTIAL_COMPONENTS");
    output.put("status", total.wtwCo2eKg() != null ? "CALCULATED" : "WTW_INCOMPLETE");
    output.put("missingComponents", missing(total));
    output.put("emptyRunningDistanceKm", emptyKm);
    output.put("totalDistanceKm", gpsKm(trip));
    output.put("allocationPolicy", LedgerMath.ALLOCATION);
    output.put(
        "allocations",
        List.of(
            Map.of(
                "shipmentId", trip.get("shipment_id"), "share", BigDecimal.ONE, "amounts", total)));
    output.put(
        "evidenceAssurance",
        "INDEPENDENT_REVIEW_OF_REFERENCED_RECORDS;"
            + " DEVICE_AUTHENTICITY_AND_FIELD_ACCURACY_NOT_ASSERTED");
    output.put(
        "scope",
        "Whole measured trip interval including declared empty, idle and auxiliaries; vehicle"
            + " operations only; no vehicle manufacture or warehouse energy");
    UUID id = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO"
            + " carbon_ledger_run(id,trip_id,version,previous_id,fuel_observation_id,electricity_evidence_id,operations_evidence_id,input_snapshot_json,output_json,dataset_hash,published_by)"
            + " VALUES(?,?,?,?,?,?,?,?,?,?,?)",
        id,
        tripId,
        version + 1,
        previous.isEmpty() ? null : previous.get(0).get("id"),
        request.fuelObservationId(),
        request.electricityObservationId(),
        request.operationsId(),
        input,
        encode(output),
        hash,
        actor);
    jdbc.update(
        "INSERT INTO carbon_current_ledger(trip_id,run_id) VALUES(?,?) ON DUPLICATE KEY UPDATE"
            + " run_id=VALUES(run_id)",
        tripId,
        id);
    audit(id, "CARBON_LEDGER_PUBLISHED", actor);
    return run(id);
  }

  private void addComponent(
      String name,
      BigDecimal quantity,
      UUID factorId,
      String fuel,
      String unit,
      String boundary,
      LedgerDtos.Publish request,
      LedgerDtos.Operations ops,
      Map<String, Object> snapshot,
      List<LedgerMath.Amounts> amounts,
      List<Map<String, Object>> components,
      List<String> ids) {
    var row = approved(factorId, "FACTOR", null, true);
    var f = decode(row.get("definition_json"), LedgerDtos.Factor.class);
    validateFactor(f);
    int startYear = ops.from().atZone(ZoneOffset.UTC).getYear(),
        endYear = ops.to().minusNanos(1).atZone(ZoneOffset.UTC).getYear();
    require(
        fuel.equals(f.fuelType()) && unit.equals(f.unit()) && boundary.equals(f.energyBoundary()),
        "Factor fuel/unit/energy boundary does not match the measured component");
    require(
        request.country().equals(f.country())
            && Objects.equals(
                "AUXILIARY".equals(name) ? request.auxiliaryFuelBlend() : request.fuelBlend(),
                f.fuelBlend())
            && startYear == endYear
            && f.activityYear() == startYear,
        "Factor country, blend or activity year does not match; split cross-year accounting first");
    require(
        !ops.from().isBefore(f.validFrom()) && !ops.to().isAfter(f.validTo()),
        "Factor validity does not cover the interval");
    var result = LedgerMath.component(quantity, f);
    amounts.add(result);
    ids.add(factorId.toString());
    snapshot.put("factor_" + name, row);
    components.add(
        Map.of(
            "name",
            name,
            "quantity",
            quantity,
            "unit",
            unit,
            "factorId",
            factorId,
            "factorVersion",
            f.version(),
            "amounts",
            result));
  }

  private void validateFactor(LedgerDtos.Factor f) {
    require(
        f.validFrom() != null && f.validTo() != null && f.validTo().isAfter(f.validFrom()),
        "Invalid factor validity interval");
    require(
        Set.of("DIESEL", "GASOLINE", "ELECTRIC").contains(f.fuelType()),
        "Unsupported energy carrier");
    require(
        ("ELECTRIC".equals(f.fuelType())
                && "KWH".equals(f.unit())
                && "ONBOARD_NET_CONSUMED_ELECTRICITY".equals(f.energyBoundary()))
            || (!"ELECTRIC".equals(f.fuelType())
                && "LITER".equals(f.unit())
                && "TANK_CONSUMED".equals(f.energyBoundary())),
        "Explicit matching unit and energy boundary required");
    require(
        f.ttwCo2KgPerUnit() != null || f.ttwCo2eKgPerUnit() != null || f.wttCo2eKgPerUnit() != null,
        "Factor must supply at least one supported gas component");
    LedgerMath.component(BigDecimal.ONE, f);
    require(
        (f.ttwCo2eKgPerUnit() == null && f.wttCo2eKgPerUnit() == null)
            || (f.gwpBasis() != null && !f.gwpBasis().isBlank()),
        "CO2e factors require their gas coverage/GWP basis");
  }

  public Map<String, Object> current(UUID tripId, String scope) {
    readRole(scope);
    return current(tripId);
  }

  public Map<String, Object> current(UUID tripId) {
    var rows =
        jdbc.queryForList("SELECT run_id FROM carbon_current_ledger WHERE trip_id=?", tripId);
    if (rows.isEmpty())
      return Map.of(
          "tripId",
          tripId,
          "current",
          false,
          "status",
          "BLOCKED",
          "reason",
          "No published reconciled-energy ledger");
    return run(UUID.fromString(rows.get(0).get("run_id").toString()));
  }

  public Map<String, Object> viewRun(UUID id, String scope) {
    readRole(scope);
    return run(id);
  }

  private Map<String, Object> run(UUID id) {
    var row = one("SELECT * FROM carbon_ledger_run WHERE id=?", id);
    JsonNode input = tree(row.remove("input_snapshot_json")),
        output = tree(row.remove("output_json"));
    row.put("inputSnapshot", input);
    row.put("output", output);
    var pointer =
        jdbc.queryForList(
            "SELECT run_id FROM carbon_current_ledger WHERE trip_id=?", row.get("trip_id"));
    boolean isCurrent = !pointer.isEmpty() && id.toString().equals(pointer.get(0).get("run_id"));
    boolean fresh = fresh(row, input);
    row.put("current", isCurrent);
    row.put("evidenceCurrent", fresh);
    row.put(
        "status",
        !fresh ? "STALE_EVIDENCE" : !isCurrent ? "SUPERSEDED" : output.path("status").asText());
    // Historical numbers stay in output; consumers must use eligibleAmounts for live accounting.
    row.put(
        "eligibleAmounts", fresh && isCurrent ? output.path("amounts") : NullNode.getInstance());
    return row;
  }

  private boolean fresh(Map<String, Object> row, JsonNode input) {
    if (!isApproved(row.get("operations_evidence_id"), "carbon_evidence_revision")) return false;
    if (row.get("fuel_observation_id") != null
        && !isApproved(row.get("fuel_observation_id"), "trip_energy_observation")) return false;
    if (row.get("electricity_evidence_id") != null
        && !isApproved(row.get("electricity_evidence_id"), "carbon_evidence_revision"))
      return false;
    for (var id : input.path("factorIds"))
      if (!isApproved(id.asText(), "carbon_evidence_revision")) return false;
    var trips =
        jdbc.queryForList("SELECT * FROM trip WHERE id=? AND NOT is_deleted", row.get("trip_id"));
    if (trips.isEmpty() || !encode(tripScope(trips.get(0))).equals(encode(input.path("trip"))))
      return false;
    var vehicles =
        jdbc.queryForList(
            "SELECT fuel_type FROM vehicle WHERE id=? AND NOT is_deleted",
            trips.get(0).get("vehicle_id"));
    return !vehicles.isEmpty()
        && Objects.equals(input.path("vehicleFuel").asText(), vehicles.get(0).get("fuel_type"));
  }

  private boolean isApproved(Object id, String table) {
    Integer n =
        jdbc.queryForObject(
            "SELECT COUNT(*) FROM " + table + " WHERE id=? AND status='APPROVED'",
            Integer.class,
            id);
    return n != null && n == 1;
  }

  public EmissionCalculationResponse accounting(UUID tripId) {
    var current = current(tripId);
    var amounts = json.valueToTree(current.get("eligibleAmounts"));
    boolean eligible = !amounts.isNull() && !amounts.isMissingNode();
    JsonNode output = json.valueToTree(current.get("output"));
    return EmissionCalculationResponse.builder()
        .id(current.get("id") == null ? null : UUID.fromString(current.get("id").toString()))
        .tripId(tripId)
        .calculationType("POST_TRIP_ACCOUNTING")
        .calculationMethod(LedgerMath.METHOD)
        .calculationStatus(Objects.toString(current.get("status"), "BLOCKED"))
        .blockedReason(
            eligible
                ? null
                : Objects.toString(
                    current.get("reason"),
                    "Evidence changed; reconcile and publish a new ledger version"))
        .accountingBoundary(output.path("accountingBoundary").asText("UNSPECIFIED"))
        .ttwCo2Kg(eligible ? number(amounts, "ttwCo2Kg") : null)
        .ttwCo2eKg(eligible ? number(amounts, "ttwCo2eKg") : null)
        .wttCo2eKg(eligible ? number(amounts, "wttCo2eKg") : null)
        .wtwCo2eKg(eligible ? number(amounts, "wtwCo2eKg") : null)
        .totalCo2eKg(eligible ? number(amounts, "wtwCo2eKg") : null)
        .totalDistanceKm(number(output, "totalDistanceKm"))
        .emptyRunningDistanceKm(number(output, "emptyRunningDistanceKm"))
        .dataQualityTier("RECONCILED_ENERGY_REFERENCED_EVIDENCE")
        .isDafApplied(false)
        .versionNumber(
            current.get("version") == null ? 0 : ((Number) current.get("version")).intValue())
        .detailsJson(encode(current))
        .build();
  }

  /** Recompute from frozen evidence even after its live approval has been superseded. */
  public Map<String, Object> replay(UUID id, String scope) {
    readRole(scope);
    var row = one("SELECT * FROM carbon_ledger_run WHERE id=?", id);
    var input = tree(row.get("input_snapshot_json"));
    var output = tree(row.get("output_json"));
    require(
        LedgerMath.METHOD.equals(input.path("method").asText()),
        "Unsupported historical calculation engine");
    var request = decode(input.path("request"), LedgerDtos.Publish.class);
    var amounts = new ArrayList<LedgerMath.Amounts>();
    if (input.has("fuelObservation")) {
      amounts.add(
          LedgerMath.component(
              number(input.path("fuelObservation"), "actual_main_liters"),
              decode(input.path("factor_MAIN").path("definition_json"), LedgerDtos.Factor.class)));
      if ("SEPARATELY_METERED".equals(request.auxiliaryCoverage()))
        amounts.add(
            LedgerMath.component(
                number(input.path("fuelObservation"), "actual_auxiliary_liters"),
                decode(
                    input.path("factor_AUXILIARY").path("definition_json"),
                    LedgerDtos.Factor.class)));
    } else {
      var electricity =
          decode(
              input.path("electricityObservation").path("definition_json"),
              LedgerDtos.Electricity.class);
      amounts.add(
          LedgerMath.component(
              electricity.counterEndKwh().subtract(electricity.counterStartKwh()),
              decode(
                  input.path("factor_ELECTRICITY").path("definition_json"),
                  LedgerDtos.Factor.class)));
    }
    var total = LedgerMath.sum(amounts);
    var ops = decode(input.path("operations").path("definition_json"), LedgerDtos.Operations.class);
    var empty =
        LedgerMath.validateLegs(
            ops, number(input.path("trip"), "actual_distance_meters").movePointLeft(3));
    boolean inputHashMatches = sha(encode(input)).equals(row.get("dataset_hash"));
    boolean amountsMatch = encode(total).equals(encode(output.path("amounts")));
    boolean legsMatch = empty.compareTo(number(output, "emptyRunningDistanceKm")) == 0;
    var expectedAllocation =
        List.of(
            Map.of(
                "shipmentId",
                input.path("trip").path("shipment_id").asText(),
                "share",
                BigDecimal.ONE,
                "amounts",
                total));
    boolean allocationMatches =
        encode(expectedAllocation).equals(encode(output.path("allocations")));
    return Map.of(
        "runId",
        id,
        "method",
        LedgerMath.METHOD,
        "datasetHashMatches",
        inputHashMatches,
        "amountsMatch",
        amountsMatch,
        "legsMatch",
        legsMatch,
        "allocationMatches",
        allocationMatches,
        "reproducible",
        inputHashMatches && amountsMatch && legsMatch && allocationMatches,
        "recomputedAmounts",
        total);
  }

  @Transactional(isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
  public Map<String, Object> exportReport(String actor, String scope) {
    auditRole(scope);
    actor(actor);
    // One consistent database snapshot, including approval states, under an explicit REPEATABLE
    // READ transaction.
    List<Map<String, Object>> included = new ArrayList<>(), excluded = new ArrayList<>();
    BigDecimal total = BigDecimal.ZERO;
    for (var row :
        jdbc.queryForList("SELECT trip_id FROM carbon_current_ledger ORDER BY trip_id")) {
      var run = current(UUID.fromString(row.get("trip_id").toString()));
      var eligible = json.valueToTree(run.get("eligibleAmounts"));
      var wtw = number(eligible, "wtwCo2eKg");
      if (wtw == null)
        excluded.add(
            Map.of(
                "tripId", row.get("trip_id"), "runId", run.get("id"), "status", run.get("status")));
      else {
        included.add(run);
        total = total.add(wtw);
      }
    }
    require(
        !included.isEmpty(), "No current complete WTW ledgers; incomplete components are not zero");
    var report =
        Map.of(
            "method",
            LedgerMath.METHOD,
            "boundary",
            "WTW",
            "includedRuns",
            included,
            "excludedRuns",
            excluded,
            "totalCo2eKg",
            total,
            "certification",
            "NOT_ASSERTED");
    String content = encode(report);
    UUID id = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO carbon_ledger_report(id,snapshot_json,content_hash,exported_by)"
            + " VALUES(?,?,?,?)",
        id,
        content,
        sha(content),
        actor);
    return report(id, scope);
  }

  public Map<String, Object> report(UUID id, String scope) {
    readRole(scope);
    var row = one("SELECT * FROM carbon_ledger_report WHERE id=?", id);
    row.put("snapshot", tree(row.remove("snapshot_json")));
    return row;
  }

  private Map<String, Object> approved(UUID id, String kind, UUID tripId, boolean lock) {
    require(id != null, "Evidence id required");
    var row =
        lock && "FACTOR".equals(kind)
            ? one("SELECT * FROM carbon_evidence_revision WHERE id=? FOR SHARE", id)
            : evidence(id, lock);
    require(
        "APPROVED".equals(row.get("status"))
            && kind.equals(row.get("kind"))
            && Objects.equals(tripId == null ? null : tripId.toString(), row.get("trip_id")),
        "Approved evidence kind/trip mismatch");
    return row;
  }

  private Map<String, Object> evidence(UUID id, boolean lock) {
    return one(
        "SELECT * FROM carbon_evidence_revision WHERE id=?" + (lock ? " FOR UPDATE" : ""), id);
  }

  private Map<String, Object> trip(UUID id, boolean lock) {
    return one(
        "SELECT * FROM trip WHERE id=? AND NOT is_deleted" + (lock ? " FOR UPDATE" : ""), id);
  }

  private Map<String, Object> one(String sql, Object id) {
    var rows = jdbc.queryForList(sql, id);
    if (rows.isEmpty())
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Evidence/trip not found");
    return rows.get(0);
  }

  private void completed(Map<String, Object> trip) {
    require(
        "COMPLETED".equals(trip.get("status")),
        "Explicitly complete the entire trip interval before reconciliation");
  }

  private String vehicleFuel(Map<String, Object> trip) {
    return Objects.toString(
        one("SELECT fuel_type FROM vehicle WHERE id=? AND NOT is_deleted", trip.get("vehicle_id"))
            .get("fuel_type"),
        "");
  }

  private Map<String, Object> tripScope(Map<String, Object> trip) {
    var result = new TreeMap<String, Object>();
    for (String key :
        List.of(
            "id",
            "shipment_id",
            "vehicle_id",
            "start_time",
            "end_time",
            "status",
            "actual_distance_meters")) result.put(key, trip.get(key));
    return result;
  }

  private void interval(Map<String, Object> trip, Instant from, Instant to) {
    var start = instant(trip.get("start_time"));
    var end = instant(trip.get("end_time"));
    require(
        from != null
            && to != null
            && to.isAfter(from)
            && !to.isAfter(Instant.now())
            && start != null
            && end != null
            && Math.abs(Duration.between(start, from).toMillis()) <= 120000
            && Math.abs(Duration.between(end, to).toMillis()) <= 120000,
        "Measurement must cover actual trip start/end (maximum 120s tolerance), not a delivery-only"
            + " segment");
  }

  private void sameInterval(LedgerDtos.Operations ops, Instant from, Instant to) {
    require(
        ops.from().equals(from) && ops.to().equals(to),
        "Energy and operation intervals must be identical");
  }

  private BigDecimal gpsKm(Map<String, Object> trip) {
    return decimal(trip.get("actual_distance_meters")).movePointLeft(3);
  }

  private Map<String, Object> requestWithoutVersion(LedgerDtos.Publish request) {
    Map<String, Object> m =
        json.convertValue(
            request, new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {});
    m.remove("expectedVersion");
    return m;
  }

  private static List<String> missing(LedgerMath.Amounts a) {
    List<String> missing = new ArrayList<>();
    if (a.ttwCo2Kg() == null) missing.add("TTW_CO2");
    if (a.ttwCo2eKg() == null) missing.add("TTW_CO2E");
    if (a.wttCo2eKg() == null) missing.add("WTT_CO2E");
    return missing;
  }

  private static BigDecimal number(JsonNode node, String field) {
    return node.path(field).isNumber() ? node.path(field).decimalValue() : null;
  }

  private static BigDecimal decimal(Object n) {
    return new BigDecimal(n.toString());
  }

  private static Instant instant(Object value) {
    return value instanceof Timestamp t
        ? t.toInstant()
        : value instanceof LocalDateTime t
            ? t.toInstant(ZoneOffset.UTC)
            : value instanceof Instant t ? t : null;
  }

  private void audit(UUID id, String action, String actor) {
    jdbc.update(
        "INSERT INTO energy_audit_event(id,reference_id,action,actor) VALUES(?,?,?,?)",
        UUID.randomUUID(),
        id,
        action,
        actor);
  }

  private JsonNode tree(Object raw) {
    try {
      return raw instanceof JsonNode n ? n : json.readTree(raw.toString());
    } catch (Exception e) {
      throw new IllegalStateException("Unreadable stored evidence", e);
    }
  }

  private <T> T decode(Object raw, Class<T> type) {
    try {
      JsonNode node = tree(raw);
      if (node.isTextual()) node = json.readTree(node.asText());
      return json.treeToValue(node, type);
    } catch (Exception e) {
      throw new IllegalStateException("Unreadable stored evidence", e);
    }
  }

  public String encode(Object value) {
    try {
      return json.writeValueAsString(canonical(json.valueToTree(normalize(value))));
    } catch (Exception e) {
      throw new IllegalStateException("Cannot encode evidence", e);
    }
  }

  private Object normalize(Object value) {
    if (value instanceof Timestamp t) return t.toInstant().toString();
    if (value instanceof LocalDateTime t) return t.toInstant(ZoneOffset.UTC).toString();
    if (value instanceof Map<?, ?> map) {
      var out = new TreeMap<String, Object>();
      map.forEach((k, v) -> out.put(k.toString(), normalize(v)));
      return out;
    }
    if (value instanceof Collection<?> list) return list.stream().map(this::normalize).toList();
    return value;
  }

  private JsonNode canonical(JsonNode value) {
    if (value.isNumber()) return DecimalNode.valueOf(value.decimalValue().stripTrailingZeros());
    if (value.isObject()) {
      ObjectNode out = json.createObjectNode();
      var keys = new TreeSet<String>();
      value.fieldNames().forEachRemaining(keys::add);
      keys.forEach(k -> out.set(k, canonical(value.get(k))));
      return out;
    }
    if (value.isArray()) {
      ArrayNode out = json.createArrayNode();
      value.forEach(v -> out.add(canonical(v)));
      return out;
    }
    return value;
  }

  public static String sha(String value) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  private static void actor(String actor) {
    require(
        actor != null && !actor.isBlank() && actor.length() <= 120, "Authenticated actor required");
  }

  private static void roles(String scope, Set<String> allowed) {
    var roles = scope == null ? List.<String>of() : Arrays.asList(scope.split("\\s+"));
    if (allowed.stream().noneMatch(r -> roles.contains("ROLE_" + r)))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Carbon ledger role required");
  }

  private static void auditRole(String scope) {
    roles(scope, Set.of("ADMIN", "ESG_AUDITOR"));
  }

  private static void sourceRole(String scope) {
    roles(scope, Set.of("ADMIN", "OPERATOR", "DISPATCHER"));
  }

  private static void readRole(String scope) {
    roles(scope, Set.of("ADMIN", "OPERATOR", "DISPATCHER", "SAFETY_MANAGER", "ESG_AUDITOR"));
  }
}
