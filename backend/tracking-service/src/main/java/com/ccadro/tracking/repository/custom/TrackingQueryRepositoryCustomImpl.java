package com.ccadro.tracking.repository.custom;

import static com.ccadro.pagination.JpaPages.filters;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Repository;

import com.ccadro.pagination.JpaPages;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;
import com.ccadro.tracking.entity.Trip;
import com.ccadro.tracking.repository.criteria.TripSearchCriteria;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class TrackingQueryRepositoryCustomImpl implements TrackingQueryRepositoryCustom {
    private final EntityManager em;

    @Override
    public PageResult<Trip> findTrips(PageInput input, TripSearchCriteria criteria) {
        return JpaPages.query(
                em,
                Trip.class,
                input,
                filters(
                        "driverId",
                        criteria.driverId(),
                        "shipmentId",
                        criteria.shipmentId() != null ? criteria.shipmentId() : criteria.shipmentIds(),
                        "status",
                        criteria.status()));
    }
}
