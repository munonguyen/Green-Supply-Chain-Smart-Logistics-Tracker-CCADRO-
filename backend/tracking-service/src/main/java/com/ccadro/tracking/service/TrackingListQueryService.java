package com.ccadro.tracking.service;

import java.util.List;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;
import com.ccadro.pagination.validation.BatchSizeValidator;
import com.ccadro.security.ServiceActor;
import com.ccadro.security.ServicePermissions;
import com.ccadro.tracking.entity.Trip;
import com.ccadro.tracking.repository.criteria.TripSearchCriteria;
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
        BatchSizeValidator.requireAtMost(shipmentIds, 100, "Tối đa 100 vận đơn mỗi lần tra cứu");
        if (access.isDriver(caller.scope())) {
            driverId = access.resolve(caller.username());
            input.setIncludeDeleted(false);
            input.setDeletedOnly(false);
        }
        return queries.findTrips(input, new TripSearchCriteria(driverId, shipmentId, shipmentIds, status));
    }
}
