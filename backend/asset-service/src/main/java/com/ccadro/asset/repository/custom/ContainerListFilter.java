package com.ccadro.asset.repository.custom;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

import jakarta.persistence.criteria.*;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.asset.entity.Container;
import com.ccadro.pagination.JpaPages;

/** The same operational rules are applied before LIMIT, including stale sensor timestamps. */
@Component
public class ContainerListFilter {
    @Value("${ccadro.container.signal-fresh-seconds:120}")
    private int freshSeconds;

    @Value("${ccadro.container.signal-future-tolerance-seconds:30}")
    private int futureSeconds;

    private static final Map<String, List<String>> TEXT = Map.ofEntries(
            Map.entry("code", List.of("containerCode")),
            Map.entry("iso", List.of("isoType")),
            Map.entry("owner", List.of("ownerName")),
            Map.entry("company", List.of("responsibleCompanyName", "responsibleCompanyCode")),
            Map.entry("shipment", List.of("assignedShipmentCode")),
            Map.entry("plate", List.of("vehicleLicensePlate")),
            Map.entry("driver", List.of("driverName", "driverPhone")),
            Map.entry("origin", List.of("originName")),
            Map.entry("destination", List.of("destinationName")),
            Map.entry("location", List.of("lastLocationName")),
            Map.entry("device", List.of("telematicsModel")),
            Map.entry("seal", List.of("eSealNumber")),
            Map.entry("csc", List.of("cscApprovalCountry", "cscApprovalReference", "cscAcepProgramNumber")),
            Map.entry("recipient", List.of("epodRecipient")));

    public BiFunction<Root<Container>, CriteriaBuilder, Predicate> build(Map<String, String> values) {
        Instant now = Instant.now();
        return (root, cb) -> {
            List<Predicate> terms = new ArrayList<>();
            for (var field : TEXT.entrySet()) {
                String value = values.get(field.getKey());
                if (value == null || value.isBlank()) continue;
                if (value.length() > 200)
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Từ khóa bộ lọc quá dài");
                for (String token : JpaPages.normalize(value).strip().split("\\s+")) {
                    List<Predicate> options = new ArrayList<>();
                    for (String property : field.getValue()) {
                        var text = cb.function(
                                "unaccent_immutable",
                                String.class,
                                cb.lower(cb.coalesce(root.get(property).as(String.class), "")));
                        options.add(cb.like(text, "%" + JpaPages.escape(token) + "%", '!'));
                        String compact = token.replaceAll("[^a-z0-9]", "");
                        if (!compact.isEmpty())
                            options.add(cb.like(
                                    cb.function(
                                            "regexp_replace",
                                            String.class,
                                            text,
                                            cb.literal("[^a-z0-9]"),
                                            cb.literal(""),
                                            cb.literal("g")),
                                    "%" + compact + "%"));
                    }
                    terms.add(cb.or(options.toArray(Predicate[]::new)));
                }
            }
            if (nonempty(values, "assignment")) {
                var linked = cb.and(
                        cb.isNotNull(root.get("assignedShipmentId")),
                        cb.isNotNull(root.get("assignedVehicleId")),
                        cb.isNotNull(root.get("assignedDriverId")));
                terms.add("linked".equals(values.get("assignment")) ? linked : cb.not(linked));
            }
            if (nonempty(values, "payloadMin"))
                terms.add(cb.ge(root.get("maxPayloadTons"), decimal(values.get("payloadMin"))));
            if (nonempty(values, "payloadMax"))
                terms.add(cb.le(root.get("maxPayloadTons"), decimal(values.get("payloadMax"))));
            if (nonempty(values, "signal")) {
                var at = root.<Instant>get("lastPositionReceivedAt");
                String signal = values.get("signal");
                switch (signal) {
                    case "fresh" -> terms.add(fresh(cb, at, now));
                    case "delayed" -> terms.add(cb.and(
                            cb.lessThan(at, now.minusSeconds(freshSeconds)),
                            cb.greaterThanOrEqualTo(at, now.minusSeconds(600))));
                    case "missing" -> terms.add(cb.lessThan(at, now.minusSeconds(600)));
                    case "unknown" -> terms.add(
                            cb.or(cb.isNull(at), cb.greaterThan(at, now.plusSeconds(futureSeconds))));
                    default -> throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST, "Trạng thái tín hiệu không hợp lệ");
                }
            }
            if ("true".equals(values.get("attentionOnly"))) terms.add(attention(root, cb, now));
            return cb.and(terms.toArray(Predicate[]::new));
        };
    }

    private Predicate attention(Root<Container> r, CriteriaBuilder cb, Instant now) {
        List<Predicate> missing = new ArrayList<>();
        for (String field : List.of(
                "responsibleCompanyName",
                "vehicleLicensePlate",
                "driverName",
                "assignedShipmentCode",
                "originName",
                "destinationName",
                "cscApprovalCountry",
                "cscApprovalReference",
                "cscInspectionScheme")) missing.add(empty(r, cb, field));
        for (String field : List.of("assignedVehicleId", "assignedDriverId", "assignedShipmentId"))
            missing.add(cb.isNull(r.get(field)));
        List<Predicate> issues = new ArrayList<>();
        issues.add(cb.and(
                r.get("status").as(String.class).in("ASSIGNED", "IN_TRANSIT"),
                cb.or(missing.toArray(Predicate[]::new))));
        List<Predicate> transit = new ArrayList<>();
        for (String field : List.of("lastTelemetryReceivedAt", "lastPositionReceivedAt", "lastEtaAt"))
            transit.add(cb.not(fresh(cb, r.get(field), now)));
        List<Predicate> reefer = new ArrayList<>();
        for (String field : List.of("supplyAirTempC", "returnAirTempC", "reeferSetPointTempC"))
            reefer.add(cb.isNull(r.get(field)));
        for (String field :
                List.of("lastSupplyAirTempAt", "lastReturnAirTempAt", "lastReeferSetPointAt", "lastReeferAlarmAt"))
            reefer.add(cb.not(fresh(cb, r.get(field), now)));
        reefer.add(empty(r, cb, "reeferTemperatureAlarmStatus"));
        reefer.add(cb.not(
                cb.upper(cb.trim(r.get("reeferTemperatureAlarmStatus"))).in("NORMAL", "OK", "CLEAR", "NO_ALARM")));
        transit.add(cb.and(cb.isTrue(r.get("isReefer")), cb.or(reefer.toArray(Predicate[]::new))));
        issues.add(cb.and(
                cb.equal(r.get("status").as(String.class), "IN_TRANSIT"), cb.or(transit.toArray(Predicate[]::new))));
        issues.add(cb.upper(r.get("eSealStatus")).in("TAMPERED", "BROKEN"));
        var date = r.<LocalDate>get("cscNextExaminationDate");
        issues.add(cb.and(
                cb.equal(r.get("cscInspectionScheme"), "PERIODIC"),
                cb.or(cb.isNull(date), cb.lessThan(date, LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))))));
        issues.add(cb.and(cb.equal(r.get("cscInspectionScheme"), "ACEP"), empty(r, cb, "cscAcepProgramNumber")));
        return cb.or(issues.toArray(Predicate[]::new));
    }

    private Predicate fresh(CriteriaBuilder cb, Expression<Instant> at, Instant now) {
        return cb.and(
                cb.isNotNull(at),
                cb.greaterThanOrEqualTo(at, now.minusSeconds(freshSeconds)),
                cb.lessThanOrEqualTo(at, now.plusSeconds(futureSeconds)));
    }

    private Predicate empty(Root<?> r, CriteriaBuilder cb, String field) {
        return cb.or(cb.isNull(r.get(field)), cb.equal(r.get(field), ""));
    }

    private static boolean nonempty(Map<String, String> values, String key) {
        return values.get(key) != null && !values.get(key).isBlank();
    }

    private BigDecimal decimal(String value) {
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tải trọng không hợp lệ");
        }
    }
}
