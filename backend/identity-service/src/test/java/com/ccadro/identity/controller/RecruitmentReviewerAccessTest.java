package com.ccadro.identity.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.ccadro.identity.dto.request.JobApplicationStageRequest;
import com.ccadro.identity.exception.AppException;
import com.ccadro.identity.service.JobApplicationService;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RecruitmentReviewerAccessTest {
    @Test void reviewerCanProcessApplicationsButCustomersAndDriversCannot() {
        var service = mock(JobApplicationService.class); var controller = new JobApplicationController(service);
        UUID id = UUID.randomUUID(); var stage = new JobApplicationStageRequest();
        controller.getApplications(null,null,null,null,"ROLE_REVIEWER");
        controller.advanceStage(id, stage, "reviewer", "ROLE_REVIEWER");
        controller.approveAndOnboard(id, null, "reviewer", "ROLE_REVIEWER");
        controller.rejectApplication(id,"Không phù hợp", "reviewer", "ROLE_REVIEWER");
        verify(service).approveAndOnboard(id,null,"reviewer");
        verify(service).advanceStage(id,stage,"reviewer");
        for (String role : new String[]{"ROLE_CUSTOMER","ROLE_DRIVER","ROLE_REVIEWER_FAKE",""}) {
            assertThrows(AppException.class, () -> controller.getApplications(null,null,null,null,role));
            assertThrows(AppException.class, () -> controller.approveAndOnboard(id,null,"customer",role));
        }
        verify(service, times(1)).getApplications(null,null,null,null);
    }
}
