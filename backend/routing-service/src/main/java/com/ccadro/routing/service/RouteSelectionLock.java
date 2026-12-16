package com.ccadro.routing.service;

import java.util.*;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/** One shipment row serializes all version writers, including dynamic reroutes. */
@Component
@RequiredArgsConstructor
public class RouteSelectionLock {
    private final JdbcTemplate jdbc;

    public void lock(UUID id, boolean initial) {
        var rows = jdbc.queryForList("SELECT status FROM shipment WHERE id=? AND NOT is_deleted FOR UPDATE", id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy vận đơn");
        Integer assigned = initial
                ? jdbc.queryForObject(
                        "SELECT COUNT(*) FROM dispatch_order WHERE shipment_id=? AND status IN"
                                + " ('PROCESSING','ASSIGNED')",
                        Integer.class,
                        id)
                : 0;
        if (initial && assigned != null && assigned > 0)
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Lệnh điều phối đang giữ tuyến; đối soát trước khi đổi tuyến");
        if (initial && !Set.of("PENDING", "PLANNED").contains(rows.get(0).get("status")))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Chuyến đã điều phối; dùng quy trình đổi tuyến");
    }
}
