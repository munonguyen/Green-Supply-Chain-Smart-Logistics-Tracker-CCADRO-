package com.ccadro.tracking.service;

import static com.ccadro.pagination.JpaPages.filters;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;
import com.ccadro.tracking.entity.Trip;
import com.ccadro.tracking.repository.custom.TrackingQueryRepositoryCustom;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class TrackingListQueryService {
    private final TrackingQueryRepositoryCustom queries;

    private final DriverTripAccess access;

    @PreAuthorize(ServicePermissions.TRACKING_READ)
    public PageResult<Trip> trips(
            PageInput input,
            UUID driverId,
            UUID shipmentId,
            List<UUID> shipmentIds,
            String status,
            ServiceActor caller) {
        if (shipmentIds != null && shipmentIds.size() > 100)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tối đa 100 vận đơn mỗi lần tra cứu");
        if (access.isDriver(caller.scope())) {
            driverId = access.resolve(caller.username());
            input.setIncludeDeleted(false);
            input.setDeletedOnly(false);
        }
        return queries.findTrips(
                input,
                filters(
                        "driverId",
                        driverId,
                        "shipmentId",
                        shipmentId != null ? shipmentId : shipmentIds,
                        "status",
                        status));
    }
}
