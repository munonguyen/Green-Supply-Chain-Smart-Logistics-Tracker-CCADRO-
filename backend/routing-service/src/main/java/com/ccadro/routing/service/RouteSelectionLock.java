package com.ccadro.routing.service;

import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.routing.repository.custom.RouteSelectionLockRepositoryCustom;

import lombok.RequiredArgsConstructor;

/** One shipment row serializes all version writers, including dynamic reroutes. */
@Component
@RequiredArgsConstructor
public class RouteSelectionLock {
    private final RouteSelectionLockRepositoryCustom queries;

    public void lock(UUID id, boolean initial) {
        var rows = queries.lockShipment(id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy vận đơn");
        Integer assigned = initial ? queries.countDispatchOrder(id) : Integer.valueOf(0);
        if (initial && assigned != null && assigned > 0)
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Lệnh điều phối đang giữ tuyến; đối soát trước khi đổi tuyến");
        if (initial && !Set.of("PENDING", "PLANNED").contains(rows.get(0).get("status")))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Chuyến đã điều phối; dùng quy trình đổi tuyến");
    }
}
