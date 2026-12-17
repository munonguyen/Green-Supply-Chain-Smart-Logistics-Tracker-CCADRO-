package com.ccadro.asset.repository.custom;

import static com.ccadro.database.utils.SqlValues.instant;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.ccadro.asset.dto.response.TransportCargoItem;
import com.ccadro.asset.dto.response.TransportHistoryEntry;
import com.ccadro.asset.repository.projection.TransportHistoryOwner;
import com.ccadro.database.utils.SqlValues;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class TransportHistoryRepositoryCustomImpl implements TransportHistoryRepositoryCustom {
    private final ObjectMapper json;
    private final NamedParameterJdbcTemplate jdbc;

    @Override
    public List<UUID> findContainer(Map<String, String> parameters) {
        return jdbc.query(
                """
            SELECT id FROM container WHERE container_code = :code
            """,
                parameters,
                (row, index) -> SqlValues.uuid(row, 1));
    }

    @Override
    public Boolean existsDriver(Map<String, UUID> parameters) {
        return jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM driver WHERE id = :id)", parameters, Boolean.class);
    }

    @Override
    public List<UUID> findStaffProfiles(Map<String, UUID> parameters) {
        return jdbc.query(
                """
            SELECT d.id FROM staff_profiles p JOIN driver d ON lower(d.account_username) = lower(p.username)
            WHERE p.id = :id AND p.role_code = 'DRIVER'
            """,
                parameters,
                (row, index) -> SqlValues.uuid(row, 1));
    }

    @Override
    public List<TransportHistoryEntry> findTransportHistory(Map<String, ?> parameters, TransportHistoryOwner owner) {
        return jdbc.query(
                """
            SELECT h.*, c.container_code, d.driver_code, d.full_name, v.plate_number,
                   CAST(COALESCE(h.cargo,m.cargo,JSON_ARRAY()) AS CHAR) AS items
            FROM transport_history h
            LEFT JOIN container c ON c.id = h.container_id
            LEFT JOIN driver d ON d.id = h.driver_id
            LEFT JOIN vehicle v ON v.id = h.vehicle_id
            LEFT JOIN LATERAL (
                SELECT JSON_ARRAYAGG(JSON_OBJECT('itemCode', item.item_code, 'name', item.cargo_name,
                    'category', item.cargo_category, 'weightKg', item.weight_kg, 'parcelCount', item.parcel_count)) AS cargo
                FROM container_cargo_manifest_item item
                WHERE item.container_code = c.container_code AND item.shipment_code <=> h.shipment_code
                  AND NOT item.is_deleted
            ) m ON h.cargo IS NULL
            WHERE %s = :id
              AND (:query = '' OR LOCATE(lower(:query),lower(concat_ws(' ', h.trip_code, h.shipment_code, c.container_code,
                    d.driver_code, d.full_name, h.origin_name, h.destination_name, v.plate_number))) > 0
                   OR EXISTS (SELECT 1 FROM JSON_TABLE(COALESCE(h.cargo,m.cargo,JSON_ARRAY()),'$[*]' COLUMNS(name TEXT PATH '$.name',itemCode TEXT PATH '$.itemCode')) AS item
                        WHERE LOCATE(lower(:query),lower(concat_ws(' ', item.name, item.itemCode))) > 0))
            ORDER BY h.occurred_at DESC, h.record_id DESC
            LIMIT :limit OFFSET :offset
            """
                        .formatted(owner.column()),
                parameters,
                (row, index) -> new TransportHistoryEntry(
                        SqlValues.uuid(row, "record_id"),
                        row.getString("trip_code"),
                        row.getString("shipment_code"),
                        row.getString("container_code"),
                        row.getString("driver_code"),
                        row.getString("full_name"),
                        row.getString("plate_number"),
                        row.getString("status"),
                        row.getString("origin_name"),
                        row.getString("destination_name"),
                        instant(row.getTimestamp("occurred_at")),
                        instant(row.getTimestamp("departed_at")),
                        instant(row.getTimestamp("arrived_at")),
                        row.getBigDecimal("cargo_weight_tons"),
                        row.getBoolean("manifest_only"),
                        row.getString("cargo") != null,
                        items(row.getString("items"))));
    }

    private List<TransportCargoItem> items(String value) {
        try {
            return json.readValue(value, new TypeReference<List<TransportCargoItem>>() {});
        } catch (JsonProcessingException error) {
            throw new IllegalStateException("Cannot read transport cargo history", error);
        }
    }
}
