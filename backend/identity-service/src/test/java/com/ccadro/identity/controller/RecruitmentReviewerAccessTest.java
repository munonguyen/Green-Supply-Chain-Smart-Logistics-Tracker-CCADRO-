package com.ccadro.identity.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.ccadro.identity.support.IdentityWebSecurityTestSupport;

class RecruitmentReviewerAccessTest extends IdentityWebSecurityTestSupport {
    @Test
    void reviewerCanProcessAndApproveApplications() throws Exception {
        actor("reviewer", "ROLE_REVIEWER");
        UUID id = UUID.randomUUID();
        mvc.perform(get("/api/v1/applications").header("Authorization", "Bearer valid"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/applications/" + id + "/approve").header("Authorization", "Bearer valid"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/applications/" + id + "/reject")
                        .param("reason", "Không phù hợp")
                        .header("Authorization", "Bearer valid"))
                .andExpect(status().isOk());
        verify(recruitment).approveAndOnboard(id, null, "reviewer");
        verify(recruitment).rejectApplication(id, "Không phù hợp", "reviewer");
    }

    @Test
    void customersDriversAndFakeReviewersCannotReviewOrApprove() throws Exception {
        UUID id = UUID.randomUUID();
        for (String role : new String[] {"ROLE_CUSTOMER", "ROLE_DRIVER", "ROLE_REVIEWER_FAKE", ""}) {
            actor("other", role);
            mvc.perform(get("/api/v1/applications").header("Authorization", "Bearer valid"))
                    .andExpect(status().isForbidden());
            mvc.perform(post("/api/v1/applications/" + id + "/approve").header("Authorization", "Bearer valid"))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(recruitment);
    }

    @Test
    void legacySafetyReviewerCannotApproveWithoutTheApproverRole() throws Exception {
        actor("safety", "ROLE_SAFETY_MANAGER");
        mvc.perform(get("/api/v1/applications").header("Authorization", "Bearer valid"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/applications/" + UUID.randomUUID() + "/approve")
                        .header("Authorization", "Bearer valid"))
                .andExpect(status().isForbidden());
    }
}
