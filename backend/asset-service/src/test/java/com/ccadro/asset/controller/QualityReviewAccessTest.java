package com.ccadro.asset.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.ccadro.asset.service.QualityReviewService;
import com.ccadro.pagination.PageInput;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class QualityReviewAccessTest {
    @Test void onlyReviewerAndAdminCanReadInternalActions() {
        var service = mock(QualityReviewService.class); var controller = new QualityReviewController(service);
        for (String scope : new String[]{"ROLE_CUSTOMER", "ROLE_DRIVER", "ROLE_OPERATOR", "ROLE_REVIEWER_FAKE", "QUALITY_REVIEW", ""}) {
            assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> controller.list(new PageInput(), null, scope)).getStatusCode().value());
        }
        verifyNoInteractions(service);
        controller.list(new PageInput(), null, "ROLE_REVIEWER QUALITY_REVIEW");
        controller.list(new PageInput(), null, "ROLE_ADMIN");
        verify(service, times(2)).list(any(), isNull());
    }
}
