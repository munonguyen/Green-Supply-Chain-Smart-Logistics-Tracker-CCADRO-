package com.ccadro.notification.service;

import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.messaging.JdbcRelayQueue;
import com.ccadro.notification.dto.request.RelayRetryRequest;
import com.ccadro.notification.repository.custom.RelayRecoveryRepositoryCustom;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class RelayRecoveryApplicationService {
    private final RelayRecoveryRepositoryCustom queries;
    private final JdbcRelayQueue queue;

    @PreAuthorize(ServicePermissions.ADMIN)
    public Map<String, Object> failed(ServiceActor caller) {
        var rows = queries.findOutboxEvent();
        return Map.of("code", 1000, "result", rows);
    }

    @PreAuthorize(ServicePermissions.ADMIN)
    public Map<String, Object> retry(String kind, UUID id, RelayRetryRequest request, ServiceActor caller) {
        JdbcRelayQueue.Queue owned =
                switch (kind) {
                    case "DISPATCH_ORDER" -> JdbcRelayQueue.Queue.SHIPMENT;
                    case "TRACKING_ALERT" -> JdbcRelayQueue.Queue.TRACKING_ALERT;
                    case "INCIDENT_ALERT" -> JdbcRelayQueue.Queue.INCIDENT_ALERT;
                    default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Loại sự kiện không hợp lệ");
                };
        boolean changed = queue.retryFailed(
                owned,
                id.toString(),
                () -> queries.insertRelayRetryAudit(
                        UUID.randomUUID().toString(),
                        id.toString(),
                        kind,
                        caller.username(),
                        request.reason().trim()));
        if (!changed)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Chỉ phát lại bản ghi lỗi đúng loại sự kiện");
        return Map.of("code", 1000, "message", "Đã xếp hàng phát lại; chưa đồng nghĩa bên nhận đã xử lý");
    }
}
