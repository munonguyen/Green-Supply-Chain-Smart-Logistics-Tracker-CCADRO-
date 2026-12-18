package com.ccadro.asset.dto.response;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record DriverDispatchAssessment(
        UUID id,
        String driverCode,
        String fullName,
        String status,
        String employeeCode,
        String verificationStatus,
        String licenseClass,
        String maskedLicense,
        LocalDate licenseIssueDate,
        LocalDate licenseExpiryDate,
        boolean healthCheckPassed,
        boolean safetyTrainingCertified,
        Integer hosContinuousMin,
        Integer hosDailyMin,
        boolean eligible,
        String qualificationIssue,
        List<String> reasons) {}
