package com.ccadro.shipment.service;

import java.util.Map;
import java.util.Objects;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.pagination.PageEnvelope;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;
import com.ccadro.shipment.dto.response.ShipmentPageResponse;
import com.ccadro.shipment.entity.Shipment;
import com.ccadro.shipment.mapper.ShipmentMapper;
import com.ccadro.shipment.repository.custom.ShipmentQueryRepositoryCustom;
import com.ccadro.shipment.utils.ShipmentPageCursor;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class ShipmentListQueryService {
    private final ShipmentQueryRepositoryCustom queries;

    private final ShipmentMapper shipments;

    @PreAuthorize(ServicePermissions.TRANSPORT_READ)
    public PageEnvelope<ShipmentPageResponse> shipments(
            PageInput input, String status, String customerId, String after) {
        return response(list(input, status, customerId, null, after), input);
    }

    @PreAuthorize("hasRole('ADMIN') or (hasRole('CUSTOMER') and #customerId.equalsIgnoreCase(principal.customerId()))")
    public PageEnvelope<ShipmentPageResponse> customer(
            String customerId,
            PageInput input,
            String status,
            String containerType,
            String after,
            ServiceActor caller) {
        if (!Objects.equals(customerId, caller.customerId())) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return response(list(input, status, caller.customerId(), containerType, after), input);
    }

    @PreAuthorize(ServicePermissions.TRANSPORT_READ)
    public Map<String, Object> summary() {
        var data = queries.countShipment();
        data.putAll(carbonSummary(null));
        data.put("statuses", queries.countShipmentForSummary());
        return data;
    }

    @PreAuthorize("hasRole('ADMIN') or (hasRole('CUSTOMER') and #customerId.equalsIgnoreCase(principal.customerId()))")
    public Map<String, Object> ownSummary(String customerId, ServiceActor caller) {
        if (!Objects.equals(caller.customerId(), customerId)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        var data = queries.countShipmentForOwnSummary(caller.customerId());
        data.putAll(carbonSummary(caller.customerId()));
        data.put("statuses", queries.countStatusesByCustomer(caller.customerId()));
        return data;
    }

    private PageResult<Shipment> list(
            PageInput input, String status, String owner, String containerType, String after) {
        return queries.list(input, status, owner, containerType, after);
    }

    private PageEnvelope<ShipmentPageResponse> response(PageResult<Shipment> rows, PageInput input) {
        String next = null;
        if (!input.isIncludeTotal() && rows.hasNext() && !rows.content().isEmpty()) {
            var last = rows.content().get(rows.content().size() - 1);
            next = new ShipmentPageCursor(last.getCreatedAt(), last.getId()).encode();
        }
        return PageEnvelope.of(new ShipmentPageResponse(rows.map(shipments::toResponse), next));
    }

    private Map<String, Object> carbonSummary(String owner) {
        return queries.carbonSummary(owner);
    }
}
