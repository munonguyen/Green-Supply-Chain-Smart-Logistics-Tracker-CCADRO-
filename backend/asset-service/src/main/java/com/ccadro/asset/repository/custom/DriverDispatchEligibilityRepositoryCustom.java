package com.ccadro.asset.repository.custom;

import java.util.List;
import java.util.UUID;

import com.ccadro.asset.dto.response.DriverDispatchAssessment;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface DriverDispatchEligibilityRepositoryCustom {
    List<DriverDispatchAssessment> findDriverDispatchQualification(Object[] parameters, UUID driverId);
}
