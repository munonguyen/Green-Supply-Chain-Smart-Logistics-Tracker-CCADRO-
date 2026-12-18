package com.ccadro.asset.controller;

import static com.ccadro.security.support.TestActors.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;

import com.ccadro.asset.service.QualityReviewService;
import com.ccadro.pagination.PageInput;

class QualityReviewAccessTest {
    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void onlyReviewerAndAdminCanReadInternalActions() {
        var service = mock(QualityReviewService.class);
        var controller = secured(new QualityReviewController(service));
        for (String scope : new String[] {
            "ROLE_CUSTOMER", "ROLE_DRIVER", "ROLE_OPERATOR", "ROLE_REVIEWER_FAKE", "QUALITY_REVIEW", ""
        }) {
            authenticate(actor("tester", scope));
            assertThrows(AccessDeniedException.class, () -> controller.list(new PageInput(), null));
        }
        verifyNoInteractions(service);
        authenticate(actor("reviewer", "ROLE_REVIEWER QUALITY_REVIEW"));
        controller.list(new PageInput(), null);
        authenticate(actor("admin", "ROLE_ADMIN"));
        controller.list(new PageInput(), null);
        verify(service, times(2)).list(any(), isNull());
    }
}
