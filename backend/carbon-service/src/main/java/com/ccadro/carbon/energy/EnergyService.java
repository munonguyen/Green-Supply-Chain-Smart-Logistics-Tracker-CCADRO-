package com.ccadro.carbon.energy;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.energy.*;
import com.ccadro.pagination.*;
import com.fasterxml.jackson.databind.*;

import io.micrometer.tracing.Tracer;

@Service
@Transactional(readOnly = true)
public class EnergyService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final Tracer tracer;
    private final int minimum;

    public EnergyService(
            JdbcTemplate jdbc,
            ObjectMapper json,
            Tracer tracer,
            @Value("${ccadro.energy.validation-minimum-per-partition:30}") int minimum) {
        this.jdbc = jdbc;
        this.json = json;
        this.tracer = tracer;
        this.minimum = minimum;
        if (minimum < 10) throw new IllegalArgumentException("Validation minimum must be at least ten per partition");
    }

    public Map<String, Object> overview(String scope) {
        read(scope);
        return Map.of(
                "profileCount",
                jdbc.queryForObject(
                        "SELECT COUNT(DISTINCT p.vehicle_id) FROM vehicle_energy_profile p JOIN vehicle v ON"
                                + " v.id=p.vehicle_id WHERE NOT v.is_deleted",
                        Long.class),
                "minimumValidationTrips",
                minimum,
                "holdoutFraction",
                .3,
                "modelVersion",
                EnergyModel.VERSION,
                "measurementScope",
                "MAIN_ENGINE_TTW_CO2",
                "factorVersion",
                FuelFactors.VERSION,
                "factorSource",
                FuelFactors.SOURCE,
                "accuracyClaim",
                "NOT_ESTABLISHED_WITHOUT_INDEPENDENT_FIELD_DATA",
                "observations",
                jdbc.queryForMap("SELECT COUNT(*) AS total,COUNT(CASE WHEN status='APPROVED' THEN 1 END) AS"
                        + " approved,COUNT(CASE WHEN status='SUBMITTED' THEN 1 END) AS awaiting_review FROM"
                        + " trip_energy_observation"));
    }

    public PageResult<Map<String, Object>> profiles(String scope, PageInput input) {
        read(scope);
        return JdbcPages.query(
                        jdbc,
                        """
SELECT p.*,v.vehicle_code,v.plate_number,checkup.report_json,
 EXISTS(SELECT 1 FROM trip_energy_observation corrected WHERE corrected.profile_id=p.id AND corrected.status='SUPERSEDED'
   AND(JSON_CONTAINS(checkup.report_json,JSON_QUOTE(corrected.id),'$.trainingIds')
   OR JSON_CONTAINS(checkup.report_json,JSON_QUOTE(corrected.id),'$.validationIds'))) AS validation_stale
FROM vehicle_energy_profile p JOIN vehicle v ON v.id=p.vehicle_id
LEFT JOIN energy_model_validation checkup ON checkup.id=(SELECT ev.id FROM energy_model_validation ev
  WHERE ev.profile_id=p.id ORDER BY ev.created_at DESC,ev.id DESC LIMIT 1)
WHERE NOT v.is_deleted AND p.revision=(SELECT MAX(n.revision) FROM vehicle_energy_profile n WHERE n.vehicle_id=p.vehicle_id)
""",
                        "vehicle_code,id",
                        Map.of(),
                        input)
                .map(row -> {
                    row.put("parameters", parse(row.remove("parameters_json")));
                    Object report = row.remove("report_json");
                    var parsed = (com.fasterxml.jackson.databind.node.ObjectNode)
                            (report == null ? json.createObjectNode().put("status", "NOT_VALIDATED") : parse(report));
                    if (truth(row.remove("validation_stale"))) {
                        parsed.put("previousStatus", parsed.path("status").asText());
                        parsed.put("status", "STALE_LABEL_CORRECTION");
                        parsed.remove("correctionFactor");
                    }
                    row.put("validation", parsed);
                    return row;
                });
    }

    public PageResult<Map<String, Object>> observations(String scope, PageInput input, UUID tripId) {
        read(scope);
        return JdbcPages.query(
                        jdbc,
                        """
SELECT o.id,o.trip_id,t.trip_code,o.profile_id,p.vehicle_id,p.parameters_json,o.method,o.actual_main_liters,
 o.actual_auxiliary_liters,o.base_predicted_main_liters,o.payload_kg,o.idle_share,o.status,o.submitted_by,
 o.reviewed_by,o.measured_to,o.submitted_at,o.profile_frozen_before_trip,o.feature_quality
FROM trip_energy_observation o JOIN vehicle_energy_profile p ON p.id=o.profile_id JOIN trip t ON t.id=o.trip_id
WHERE (:trip='' OR o.trip_id=:trip)
""",
                        "submitted_at DESC,id DESC",
                        Map.of("trip", tripId == null ? "" : tripId.toString()),
                        input)
                .map(row -> {
                    String fuel = parse(row.remove("parameters_json"))
                            .path("fuelType")
                            .asText();
                    row.put("fuelType", fuel);
                    row.put(
                            "ttwMainCo2Kg",
                            "APPROVED".equals(row.get("status"))
                                    ? number(row, "actual_main_liters") * FuelFactors.ttwCo2KgPerLiter(fuel)
                                    : null);
                    return row;
                });
    }

    public Map<String, Object> observationView(UUID id, String scope) {
        read(scope);
        return observation(id);
    }

    @Transactional
    public Map<String, Object> saveProfile(UUID vehicleId, EnergyDtos.SaveProfile request, String actor, String scope) {
        auditRole(scope);
        actor(actor);
        var vehicle = vehicle(vehicleId, true);
        var old = jdbc.queryForList(
                "SELECT revision FROM vehicle_energy_profile WHERE vehicle_id=? ORDER BY revision DESC" + " LIMIT 1",
                vehicleId);
        long revision = old.isEmpty() ? -1 : ((Number) old.get(0).get("revision")).longValue();
        require(
                request.expectedRevision() != null && request.expectedRevision() == revision,
                "Hồ sơ đã thay đổi; tải lại trước khi lưu");
        EnergyModel.Profile p = request.parameters();
        require(p != null, "Thiếu hồ sơ kỹ thuật");
        String fuel = Objects.toString(vehicle.get("fuel_type"), "").toUpperCase(Locale.ROOT);
        require(fuel.equals(p.fuelType()), "Hồ sơ năng lượng phải đúng nhiên liệu của xe");
        double sourceEmpty = number(vehicle, "empty_weight_tons") * 1000,
                capacity = number(vehicle, "max_payload_tons") * 1000;
        require(sourceEmpty > 0 && capacity > 0, "Cần xác minh khối lượng rỗng và tải trọng cho phép của xe trước");
        require(
                p.emptyMassKg() >= sourceEmpty && p.maxGrossMassKg() <= p.emptyMassKg() + capacity + .001,
                "Khối lượng tổ hợp phải bao gồm xe/container rỗng và không vượt tải trọng xe");
        require(
                request.evidenceReference() != null
                        && request.evidenceReference().strip().length() >= 10,
                "Cần căn cứ OEM hoặc dữ liệu thử nghiệm cho hồ sơ");
        UUID id = UUID.randomUUID();
        String parameters = encode(p), key = sha(EnergyModel.VERSION + parameters);
        jdbc.update(
                "INSERT INTO"
                        + " vehicle_energy_profile(id,vehicle_id,revision,model_key,parameters_json,evidence_reference,created_by)"
                        + " VALUES(?,?,?,?,CAST(? AS JSON),?,?)",
                id,
                vehicleId,
                revision + 1,
                key,
                parameters,
                request.evidenceReference().strip(),
                actor);
        audit(id, "PROFILE_CREATED", actor);
        return profile(id);
    }

    public Map<String, Object> estimate(EnergyDtos.Estimate request, String scope) {
        read(scope);
        var record = profile(request.profileId());
        var p = parameters(record);
        var estimate = EnergyModel.estimate(p, request.payloadKg(), request.segments());
        return estimateView(record, p, estimate);
    }

    @Transactional
    public Map<String, Object> observe(EnergyDtos.Observation request, String actor, String scope) {
        actor(actor);
        requireRoles(scope, Set.of("ADMIN", "DRIVER", "DISPATCHER", "OPERATOR"));
        var trips = jdbc.queryForList("SELECT * FROM trip WHERE id=? AND NOT is_deleted FOR UPDATE", request.tripId());
        require(!trips.isEmpty(), "Không tìm thấy chuyến vận chuyển");
        var trip = trips.get(0);
        if (!has(scope, "ADMIN") && !has(scope, "DISPATCHER") && !has(scope, "OPERATOR")) {
            Integer own = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM driver WHERE id=? AND account_username=? AND NOT is_deleted",
                    Integer.class,
                    trip.get("driver_id"),
                    actor);
            require(own != null && own == 1, "Tài xế chỉ nộp phép đo cho chuyến của mình");
        }
        require("COMPLETED".equals(trip.get("status")), "Chỉ đối chiếu tiêu thụ cả chuyến sau khi đã hoàn tất");
        var record = profile(request.profileId());
        require(
                Objects.equals(record.get("vehicle_id").toString(), Objects.toString(trip.get("vehicle_id"), "")),
                "Hồ sơ không thuộc xe của chuyến");
        require(
                request.measuredFrom() != null
                        && request.measuredTo() != null
                        && request.measuredTo().isAfter(request.measuredFrom()),
                "Khoảng đo không hợp lệ");
        Instant start = instant(trip.get("start_time")), end = instant(trip.get("end_time"));
        require(start != null && end != null, "Chuyến cần có thời điểm bắt đầu/kết thúc thực tế");
        require(
                Math.abs(Duration.between(start, request.measuredFrom()).toSeconds()) <= 120
                        && Math.abs(Duration.between(end, request.measuredTo()).toSeconds()) <= 120,
                "Chỉ số nhiên liệu phải phủ cả chuyến, lệch mốc tối đa 120 giây");
        require(!request.measuredTo().isAfter(Instant.now()), "Không nhận phép đo tương lai");
        double payload = payload(trip.get("shipment_id"));
        if (request.actualPayloadKg() != null) {
            require(
                    request.payloadEvidenceReference() != null
                            && request.payloadEvidenceReference().strip().length() >= 10,
                    "Khối lượng thực cần phiếu cân/nguồn đối chiếu");
            EnergyModel.range(request.actualPayloadKg(), 0, 100000, "Tải trọng thực kg");
            payload = request.actualPayloadKg();
        }
        var p = parameters(record);
        var prediction = EnergyModel.estimate(p, payload, request.segments());
        double elapsed =
                Duration.between(request.measuredFrom(), request.measuredTo()).toMillis() / 1000.0;
        require(
                elapsed > 0 && Math.abs(prediction.elapsedSeconds() - elapsed) <= Math.max(2, elapsed * .05),
                "Các đoạn chạy/chờ/tắt máy phải phủ ít nhất 95% thời gian đo, không cộng trùng");
        double actual = EnergyModel.actualConsumed(
                request.method(),
                request.counterOrTankStart(),
                request.counterOrTankEnd(),
                request.refueledLiters(),
                request.removedLiters());
        Double auxiliary = null;
        if (request.auxiliaryCounterStart() != null || request.auxiliaryCounterEnd() != null)
            auxiliary = EnergyModel.actualConsumed(
                    "CAN_CONSUMED_COUNTER", request.auxiliaryCounterStart(), request.auxiliaryCounterEnd(), 0, 0);
        require(
                actual / elapsed * 3600 <= 500,
                "Vượt ngưỡng kiểm tra đơn vị/bộ đếm 500 lít/giờ; cần đối soát nguồn đo");
        require(actual <= 100000, "Khoảng đo nhiên liệu vượt phạm vi; kiểm tra đơn vị hoặc reset bộ đếm");
        require(
                request.evidenceReference() != null
                        && request.evidenceReference().strip().length() >= 10,
                "Thiếu bằng chứng chỉ số/cân bằng bồn");
        double gps = trip.get("actual_distance_meters") instanceof Number n ? n.doubleValue() : 0;
        boolean distanceMatches = gps > 0 && Math.abs(prediction.distanceKm() * 1000 - gps) <= Math.max(100, gps * .05);
        boolean essentialFeatures =
                request.segments().stream().allMatch(s -> s.stopStartCount() != null && s.gradePercent() != null);
        String featureQuality = distanceMatches && request.actualPayloadKg() != null && essentialFeatures
                ? "READY_FOR_RETROSPECTIVE_VALIDATION"
                : "MISSING_OR_UNRECONCILED_OPERATING_DATA";
        UUID id = UUID.randomUUID();
        jdbc.update(
                """
INSERT INTO trip_energy_observation(id,trip_id,profile_id,measured_from,measured_to,method,actual_main_liters,
 actual_auxiliary_liters,base_predicted_main_liters,payload_kg,idle_share,profile_frozen_before_trip,feature_quality,conditions_json,measurement_json,evidence_reference,submitted_by)
VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,CAST(? AS JSON),CAST(? AS JSON),?,?)
""",
                id,
                request.tripId(),
                request.profileId(),
                request.measuredFrom(),
                request.measuredTo(),
                request.method(),
                actual,
                auxiliary,
                prediction.mainEngineLiters(),
                payload,
                prediction.idleSeconds() / elapsed,
                !instant(record.get("created_at")).isAfter(start),
                featureQuality,
                encode(request.segments()),
                encode(request),
                request.evidenceReference(),
                actor);
        audit(id, "OBSERVATION_SUBMITTED", actor);
        return observation(id);
    }

    @Transactional
    public Map<String, Object> review(UUID id, EnergyDtos.Review request, String actor, String scope) {
        auditRole(scope);
        actor(actor);
        var rows = jdbc.queryForList("SELECT * FROM trip_energy_observation WHERE id=? FOR UPDATE", id);
        require(!rows.isEmpty(), "Không tìm thấy phép đo");
        var row = rows.get(0);
        require("SUBMITTED".equals(row.get("status")), "Phép đo đã được thẩm định");
        require(
                !actor.equalsIgnoreCase(Objects.toString(row.get("submitted_by"), "")),
                "Người nộp không được tự duyệt số liệu");
        require(
                request.evidenceReference() != null
                        && request.evidenceReference().strip().length() >= 10,
                "Cần ghi căn cứ đối chiếu bộ đếm/chứng từ");
        // Lock the trip to serialize two concurrent approvals for the same trip, including corrections.
        jdbc.queryForList("SELECT id FROM trip WHERE id=? FOR UPDATE", row.get("trip_id"));
        if (request.approve())
            jdbc.update(
                    "UPDATE trip_energy_observation SET status='SUPERSEDED' WHERE trip_id=? AND" + " status='APPROVED'",
                    row.get("trip_id"));
        jdbc.update(
                "UPDATE trip_energy_observation SET"
                        + " status=?,reviewed_by=?,review_reference=?,reviewed_at=NOW(6) WHERE id=?",
                request.approve() ? "APPROVED" : "REJECTED",
                actor,
                request.evidenceReference(),
                id);
        audit(id, request.approve() ? "OBSERVATION_APPROVED" : "OBSERVATION_REJECTED", actor);
        return observation(id);
    }

    @Transactional
    public Map<String, Object> validate(UUID profileId, String actor, String scope) {
        auditRole(scope);
        actor(actor);
        var p = profile(profileId);
        vehicle(UUID.fromString(p.get("vehicle_id").toString()), true);
        var rows = jdbc.queryForList(
                "SELECT"
                        + " id,measured_to,base_predicted_main_liters,actual_main_liters,payload_kg,idle_share"
                        + " FROM trip_energy_observation WHERE profile_id=? AND status='APPROVED' AND"
                        + " profile_frozen_before_trip=true AND"
                        + " feature_quality='READY_FOR_RETROSPECTIVE_VALIDATION' AND"
                        + " base_predicted_main_liters>0 ORDER BY measured_to,id",
                profileId);
        var samples = rows.stream()
                .map(r -> new Calibration.Sample(
                        r.get("id").toString(),
                        instant(r.get("measured_to")),
                        number(r, "base_predicted_main_liters"),
                        number(r, "actual_main_liters"),
                        number(r, "payload_kg"),
                        number(r, "idle_share")))
                .toList();
        var report = Calibration.evaluate(samples, minimum);
        String hash = sha(encode(samples));
        var existing = jdbc.queryForList(
                "SELECT id,report_json FROM energy_model_validation WHERE profile_id=? AND" + " dataset_hash=?",
                profileId,
                hash);
        if (!existing.isEmpty())
            return Map.of(
                    "id",
                    existing.get(0).get("id"),
                    "report",
                    parse(existing.get(0).get("report_json")));
        UUID id = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO"
                        + " energy_model_validation(id,profile_id,dataset_hash,status,report_json,created_by)"
                        + " VALUES(?,?,?,?,CAST(? AS JSON),?)",
                id,
                profileId,
                hash,
                report.status(),
                encode(report),
                actor);
        audit(id, "VALIDATION_RECORDED", actor);
        return Map.of("id", id, "report", report);
    }

    public Map<String, Object> observation(UUID id) {
        var rows = jdbc.queryForList("SELECT * FROM trip_energy_observation WHERE id=?", id);
        require(!rows.isEmpty(), "Không tìm thấy phép đo");
        var row = rows.get(0);
        var record = profile(UUID.fromString(row.get("profile_id").toString()));
        var p = parameters(record);
        boolean approved = "APPROVED".equals(row.get("status"));
        row.put("measurementVerification", approved ? "INDEPENDENT_REVIEW" : "NOT_APPROVED");
        row.put(
                "ttwMainCo2Kg",
                approved ? number(row, "actual_main_liters") * FuelFactors.ttwCo2KgPerLiter(p.fuelType()) : null);
        row.put(
                "ttwAuxiliaryCo2Kg",
                approved && row.get("actual_auxiliary_liters") != null
                        ? number(row, "actual_auxiliary_liters") * FuelFactors.ttwCo2KgPerLiter(p.fuelType())
                        : null);
        row.put("boundary", "MAIN_ENGINE_TTW_CO2; AUXILIARY_ONLY_WHEN_SEPARATELY_MEASURED");
        row.put("co2DirectlyMeasured", false);
        row.put("factorVersion", FuelFactors.VERSION);
        return row;
    }

    private Map<String, Object> estimateView(
            Map<String, Object> record, EnergyModel.Profile p, EnergyModel.Estimate base) {
        var validation = validation(record.get("id").toString());
        double payload = base.grossMassKg() - p.emptyMassKg(),
                idleShare = base.elapsedSeconds() > 0 ? base.idleSeconds() / base.elapsedSeconds() : 0;
        boolean applicable = validation.path("status").asText().startsWith("HOLDOUT_WITHIN_")
                && validation.hasNonNull("correctionFactor")
                && validation.hasNonNull("minPayloadKg")
                && validation.hasNonNull("minIdleShare")
                && payload >= validation.path("minPayloadKg").asDouble()
                && payload <= validation.path("maxPayloadKg").asDouble()
                && idleShare >= validation.path("minIdleShare").asDouble()
                && idleShare <= validation.path("maxIdleShare").asDouble();
        double factor = applicable ? validation.path("correctionFactor").asDouble() : 1;
        var result = new LinkedHashMap<String, Object>();
        result.put("base", base);
        result.put("mainEngineLiters", base.mainEngineLiters() * factor);
        result.put("auxiliaryLiters", base.auxiliaryLiters());
        result.put("totalLiters", base.mainEngineLiters() * factor + base.auxiliaryLiters());
        result.put(
                "ttwCo2Kg",
                (base.mainEngineLiters() * factor + base.auxiliaryLiters())
                        * FuelFactors.ttwCo2KgPerLiter(p.fuelType()));
        result.put("correctionFactor", factor);
        result.put("correctionApplied", applicable);
        result.put("correctionScope", "ONLY_ACCEPTED_HOLDOUT_WITHIN_OBSERVED_PAYLOAD_AND_IDLE_DOMAIN");
        result.put("validation", validation);
        result.put("quality", "MODELED_NOT_DIRECT_CO2_MEASUREMENT");
        result.put("factorVersion", FuelFactors.VERSION);
        result.put("factorSource", FuelFactors.SOURCE);
        result.put("profileId", record.get("id"));
        return result;
    }

    private JsonNode validation(String id) {
        var rows = jdbc.queryForList(
                """
SELECT v.report_json,EXISTS(SELECT 1 FROM trip_energy_observation corrected
 WHERE corrected.profile_id=v.profile_id AND corrected.status='SUPERSEDED'
 AND(JSON_CONTAINS(v.report_json,JSON_QUOTE(corrected.id),'$.trainingIds') OR JSON_CONTAINS(v.report_json,JSON_QUOTE(corrected.id),'$.validationIds'))) AS stale
 FROM energy_model_validation v WHERE v.profile_id=? ORDER BY v.created_at DESC,v.id DESC LIMIT 1
""",
                id);
        if (rows.isEmpty()) return json.createObjectNode().put("status", "NOT_VALIDATED");
        var report = (com.fasterxml.jackson.databind.node.ObjectNode)
                parse(rows.get(0).get("report_json"));
        if (truth(rows.get(0).get("stale"))) {
            report.put("previousStatus", report.path("status").asText());
            report.put("status", "STALE_LABEL_CORRECTION");
            report.remove("correctionFactor");
        }
        return report;
    }

    private static boolean truth(Object v) {
        return Boolean.TRUE.equals(v) || v instanceof Number n && n.intValue() == 1;
    }

    private Map<String, Object> profile(UUID id) {
        var rows = jdbc.queryForList("SELECT * FROM vehicle_energy_profile WHERE id=?", id);
        require(!rows.isEmpty(), "Không tìm thấy phiên bản hồ sơ xe");
        return rows.get(0);
    }

    private EnergyModel.Profile parameters(Map<String, Object> p) {
        try {
            return json.readValue(p.get("parameters_json").toString(), EnergyModel.Profile.class);
        } catch (Exception e) {
            throw new IllegalStateException("Invalid persisted energy profile", e);
        }
    }

    private Map<String, Object> vehicle(UUID id, boolean lock) {
        var rows = jdbc.queryForList(
                "SELECT * FROM vehicle WHERE id=? AND NOT is_deleted" + (lock ? " FOR UPDATE" : ""), id);
        require(!rows.isEmpty(), "Không tìm thấy xe");
        return rows.get(0);
    }

    private double payload(Object shipment) {
        var rows = jdbc.queryForList("SELECT cargo_weight_tons FROM shipment WHERE id=? AND NOT is_deleted", shipment);
        require(!rows.isEmpty() && rows.get(0).get("cargo_weight_tons") != null, "Thiếu tải trọng thực tế của vận đơn");
        return number(rows.get(0), "cargo_weight_tons") * 1000;
    }

    private void audit(UUID ref, String action, String actor) {
        var span = tracer.currentSpan();
        jdbc.update(
                "INSERT INTO energy_audit_event(id,reference_id,action,actor,trace_id) VALUES(?,?,?,?,?)",
                UUID.randomUUID(),
                ref,
                action,
                actor,
                span == null ? null : span.context().traceId());
        org.slf4j.LoggerFactory.getLogger("energy.audit")
                .info("event=energy.workflow action={} reference={}", action, ref);
    }

    private String encode(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid energy data", e);
        }
    }

    private JsonNode parse(Object value) {
        try {
            return json.readTree(value.toString());
        } catch (Exception e) {
            throw new IllegalStateException("Invalid persisted energy JSON", e);
        }
    }

    private static String sha(String value) {
        try {
            return HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static double number(Map<String, Object> row, String key) {
        Object value = row.get(key);
        if (!(value instanceof Number n) || !Double.isFinite(n.doubleValue()))
            throw new IllegalArgumentException("Thiếu giá trị hữu hạn: " + key);
        return n.doubleValue();
    }

    private static Instant instant(Object value) {
        if (value instanceof java.sql.Timestamp t) return t.toInstant();
        if (value instanceof Instant i) return i;
        return null;
    }

    private static boolean has(String scope, String role) {
        return scope != null && Arrays.asList(scope.split("\\s+")).contains("ROLE_" + role);
    }

    private static void requireRoles(String scope, Set<String> roles) {
        if (roles.stream().noneMatch(r -> has(scope, r)))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Không có quyền thao tác dữ liệu năng lượng");
    }

    private static void read(String scope) {
        requireRoles(scope, Set.of("ADMIN", "OPERATOR", "DISPATCHER", "SAFETY_MANAGER", "ESG_AUDITOR"));
    }

    private static void auditRole(String scope) {
        requireRoles(scope, Set.of("ADMIN", "OPERATOR", "ESG_AUDITOR"));
    }

    private static void actor(String actor) {
        require(actor != null && !actor.isBlank(), "Thiếu danh tính người thao tác");
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, message);
    }
}
