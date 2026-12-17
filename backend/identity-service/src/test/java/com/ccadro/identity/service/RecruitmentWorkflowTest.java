package com.ccadro.identity.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;

import com.ccadro.identity.dto.request.JobApplicationDecisionRequest;
import com.ccadro.identity.entity.JobApplication;
import com.ccadro.identity.exception.AppException;
import com.ccadro.identity.repository.JobApplicationRepository;
import com.ccadro.identity.repository.StaffProfileRepository;
import com.ccadro.identity.repository.UserRepository;
import com.ccadro.identity.validation.JobApplicationValidator;
import com.ccadro.identity.validation.StaffComplianceValidator;

class RecruitmentWorkflowTest {
    final JobApplicationValidator validator = new JobApplicationValidator(
            mock(JobApplicationRepository.class),
            mock(UserRepository.class),
            mock(StaffProfileRepository.class),
            new StaffComplianceValidator());

    @Test
    void cannotSkipOrRewindAndClosedApplicationsStayClosed() {
        var app = JobApplication.builder().applicationStatus("SUBMITTED").build();
        assertThrows(AppException.class, () -> validator.validateStageStatus(app, "COMPLIANCE_CHECKING"));
        assertEquals("SCREENING", validator.validateStageStatus(app, "SCREENING"));
        app.setApplicationStatus("SCREENING");
        assertEquals("SCREENING", validator.validateStageStatus(app, "SCREENING"));
        assertThrows(AppException.class, () -> validator.validateStageStatus(app, "SUBMITTED"));
        assertEquals("REJECTED", validator.validateStageStatus(app, "REJECTED"));
        app.setApplicationStatus("REJECTED");
        assertThrows(AppException.class, () -> validator.validateStageStatus(app, "SCREENING"));
    }

    @Test
    void onboardingFlagsCannotBypassTheInterviewStageOrFailedDrivingTest() {
        var app = JobApplication.builder()
                .applicationStatus("SCREENING")
                .appliedRoleCode("DRIVER")
                .build();
        var flags = JobApplicationDecisionRequest.builder()
                .approveComplianceNow(true)
                .healthCheckPassed(true)
                .backgroundCheckPassed(true)
                .safetyTrainingCertified(true)
                .build();
        assertThrows(AppException.class, () -> validator.validateReadyForOnboarding(app, flags));
        app.setApplicationStatus("COMPLIANCE_CHECKING");
        app.setDriveTestPassed(false);
        var error = assertThrows(AppException.class, () -> validator.validateReadyForOnboarding(app, flags));
        assertTrue(error.getMessage().contains("lái thử"));
    }
}
