package com.ccadro.tracking.repository.custom;

import java.util.Map;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Repository;

import com.ccadro.pagination.JpaPages;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;
import com.ccadro.tracking.entity.Trip;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class TrackingQueryRepositoryCustomImpl implements TrackingQueryRepositoryCustom {
    private final EntityManager em;

    @Override
    public PageResult<Trip> findTrips(PageInput input, Map<String, Object> parameters) {
        return JpaPages.query(em, Trip.class, input, parameters);
    }
}
