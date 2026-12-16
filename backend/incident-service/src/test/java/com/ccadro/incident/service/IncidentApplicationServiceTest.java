package com.ccadro.incident.service;

import static com.ccadro.security.support.TestActors.actor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.ccadro.incident.dto.request.ExceptionResolutionRequest;
import com.ccadro.incident.dto.request.FieldIncidentCreateRequest;
import com.ccadro.incident.exception.AppException;
import com.ccadro.incident.exception.ErrorCode;

class IncidentApplicationServiceTest {
    final FieldIncidentService incidents = mock(FieldIncidentService.class);
    final IncidentActorAccess access = mock(IncidentActorAccess.class);
    final IncidentApplicationService application = new IncidentApplicationService(incidents, access);

    @Test
    void aForbiddenIncidentCannotBeCreatedAfterMovingTheGuardOutOfTheController() {
        var caller = actor("driver", "ROLE_DRIVER");
        var request = new FieldIncidentCreateRequest();
        doThrow(new AppException(ErrorCode.UNAUTHORIZED))
                .when(access)
                .requireOwner(request.getDriverId(), request.getTripId(), caller.username(), caller.scope());
        assertThrows(AppException.class, () -> application.create(request, caller));
        verifyNoInteractions(incidents);
    }

    @Test
    void resolutionRecordsTheVerifiedReviewer() {
        var request = new ExceptionResolutionRequest();
        request.setReviewedBy("forged");
        var id = UUID.randomUUID();
        application.resolveIncident(id, request, actor("operator", "ROLE_OPERATOR"));
        assertEquals("operator", request.getReviewedBy());
        verify(access).staff("operator", "ROLE_OPERATOR");
        verify(incidents).resolveIncident(id, request);
    }
}
