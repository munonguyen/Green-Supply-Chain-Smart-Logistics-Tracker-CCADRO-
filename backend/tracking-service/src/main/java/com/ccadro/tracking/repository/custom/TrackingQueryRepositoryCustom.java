package com.ccadro.tracking.repository.custom;

import java.util.Map;

import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;
import com.ccadro.tracking.entity.Trip;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface TrackingQueryRepositoryCustom {
    PageResult<Trip> findTrips(PageInput input, Map<String, Object> parameters);
}
