package com.ccadro.asset.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.asset.dto.response.TransportHistoryEntry;
import com.ccadro.asset.exception.AppException;
import com.ccadro.asset.exception.ErrorCode;
import com.ccadro.asset.repository.custom.TransportHistoryRepositoryCustom;
import com.ccadro.asset.repository.projection.TransportHistoryOwner;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TransportHistoryService {
    private final TransportHistoryRepositoryCustom queries;
    private static final int PAGE_SIZE = 20;

    public record History(List<TransportHistoryEntry> entries, boolean hasMore, boolean linked) {}

    public History container(String code, int page, String query) {
        var ids = queries.findContainer(Map.of("code", code));
        if (ids.isEmpty()) throw new AppException(ErrorCode.CONTAINER_NOT_FOUND);
        return history(TransportHistoryOwner.CONTAINER, ids.get(0), page, query);
    }

    public History driver(UUID id, int page, String query) {
        if (!Boolean.TRUE.equals(queries.existsDriver(Map.of("id", id)))) {
            throw new AppException(ErrorCode.DRIVER_NOT_FOUND);
        }
        return history(TransportHistoryOwner.DRIVER, id, page, query);
    }

    public History staffDriver(UUID id, int page, String query) {
        var drivers = queries.findStaffProfiles(Map.of("id", id));
        if (drivers.size() != 1) return new History(List.of(), false, false);
        return history(TransportHistoryOwner.DRIVER, drivers.get(0), page, query);
    }

    private History history(TransportHistoryOwner owner, UUID id, int page, String query) {
        if (page < 0 || query.length() > 120) throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT);
        var rows = queries.findTransportHistory(
                Map.of("id", id, "limit", PAGE_SIZE + 1, "offset", (long) page * PAGE_SIZE, "query", query.trim()),
                owner);
        return new History(
                List.copyOf(rows.subList(0, Math.min(rows.size(), PAGE_SIZE))), rows.size() > PAGE_SIZE, true);
    }
}
