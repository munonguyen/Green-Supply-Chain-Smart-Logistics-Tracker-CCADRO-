package com.ccadro.asset.service;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.ccadro.asset.dto.response.DriverDispatchAssessment;
import com.ccadro.asset.exception.AppException;
import com.ccadro.asset.exception.ErrorCode;
import com.ccadro.asset.repository.custom.DriverDispatchEligibilityRepositoryCustom;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class DriverDispatchEligibility {
    private final DriverDispatchEligibilityRepositoryCustom queries;

    public List<DriverDispatchAssessment> list() {
        return load(null);
    }

    public DriverDispatchAssessment get(UUID driverId) {
        return load(driverId).stream().findFirst().orElseThrow(() -> new AppException(ErrorCode.DRIVER_NOT_FOUND));
    }

    public DriverDispatchAssessment requireAvailable(UUID driverId) {
        DriverDispatchAssessment assessment = get(driverId);
        if (!assessment.eligible()) {
            throw new AppException(ErrorCode.DRIVER_NOT_AVAILABLE, String.join(" · ", assessment.reasons()));
        }
        return assessment;
    }

    private List<DriverDispatchAssessment> load(UUID driverId) {

        return queries.findDriverDispatchQualification(
                driverId == null ? new Object[0] : new Object[] {driverId}, driverId);
    }
}
