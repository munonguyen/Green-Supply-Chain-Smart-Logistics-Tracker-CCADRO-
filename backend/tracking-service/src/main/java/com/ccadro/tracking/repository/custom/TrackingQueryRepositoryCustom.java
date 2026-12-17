package com.ccadro.tracking.repository.custom;

import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;
import com.ccadro.tracking.entity.Trip;
import com.ccadro.tracking.repository.criteria.TripSearchCriteria;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface TrackingQueryRepositoryCustom {
    PageResult<Trip> findTrips(PageInput input, TripSearchCriteria criteria);
}
