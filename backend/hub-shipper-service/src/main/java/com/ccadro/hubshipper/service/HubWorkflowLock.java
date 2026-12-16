package com.ccadro.hubshipper.service;

import java.util.*;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * READ_COMMITTED writes lock shippers, then items, in sorted order. Assignment also locks the hub.
 */
@Component
@lombok.RequiredArgsConstructor
public class HubWorkflowLock {
    private final JdbcTemplate db;

    public void hub(String code) {
        if (code == null
                || db.queryForList(
                                "SELECT hub_code FROM local_distribution_hub WHERE hub_code=? FOR UPDATE",
                                String.class,
                                code.trim())
                        .isEmpty()) throw new IllegalArgumentException("Không tìm thấy Trụ sở");
    }

    public void shipper(String code) {
        if (code == null
                || db.queryForList(
                                "SELECT shipper_code FROM hub_local_shipper WHERE shipper_code=? FOR UPDATE",
                                String.class,
                                code.trim())
                        .isEmpty()) throw new IllegalArgumentException("Không tìm thấy Shipper");
    }

    public void items(List<String> codes) {
        var bindings = new TreeMap<String, String>();
        for (String code : codes) {
            String key = code.trim().toUpperCase(Locale.ROOT);
            var rows = db.queryForList(
                    "SELECT assigned_shipper_code FROM container_cargo_manifest_item WHERE item_code=?", key);
            if (rows.isEmpty()) throw new IllegalArgumentException("Không tìm thấy kiện hàng");
            bindings.put(key, (String) rows.get(0).get("assigned_shipper_code"));
        }
        bindings.values().stream().filter(Objects::nonNull).distinct().sorted().forEach(this::shipper);
        for (var binding : bindings.entrySet()) {
            var rows = db.queryForList(
                    "SELECT assigned_shipper_code FROM container_cargo_manifest_item WHERE item_code=?" + " FOR UPDATE",
                    binding.getKey());
            if (rows.isEmpty() || !Objects.equals(rows.get(0).get("assigned_shipper_code"), binding.getValue()))
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT, "Phân công vừa thay đổi; hãy tải lại và thử lại");
        }
    }
}
