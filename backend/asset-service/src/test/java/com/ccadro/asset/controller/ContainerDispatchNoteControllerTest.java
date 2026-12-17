package com.ccadro.asset.controller;

import static com.ccadro.security.support.TestActors.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;

import com.ccadro.asset.dto.request.ContainerNoteRequest;
import com.ccadro.asset.entity.Container;
import com.ccadro.asset.entity.enums.ContainerStatus;
import com.ccadro.asset.repository.ContainerRepository;
import com.ccadro.asset.repository.custom.ContainerDispatchNoteRepositoryCustomImpl;
import com.ccadro.asset.service.ContainerDispatchNoteApplicationService;

class ContainerDispatchNoteControllerTest {
    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void noteCanBeRecordedInTransitWithoutChangingTripOrTelemetry() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ContainerRepository containers = mock(ContainerRepository.class);
        Container container = Container.builder()
                .containerCode("TEST01")
                .status(ContainerStatus.IN_TRANSIT)
                .build();
        when(containers.findForControlUpdate("TEST01")).thenReturn(Optional.of(container));
        var controller = secured(new ContainerDispatchNoteApplicationService(
                new ContainerDispatchNoteRepositoryCustomImpl(jdbc), containers));
        authenticate(actor("dispatcher", "ROLE_DISPATCHER"));
        var response = controller.create(
                "TEST01",
                new ContainerNoteRequest("DELAY", "  Chờ cổng cảng xác nhận  "),
                actor("dispatcher", "ROLE_DISPATCHER"));
        assertEquals("Chờ cổng cảng xác nhận", response.content());
        assertEquals("dispatcher", response.createdBy());
        assertNotNull(response.createdAt());
        assertEquals(ContainerStatus.IN_TRANSIT, container.getStatus());
        assertNull(container.getLastTelemetryReceivedAt());
        verify(jdbc).update(contains("INSERT INTO container_dispatch_note"), any(Object[].class));
        verify(containers, never()).save(any());
    }

    @Test
    void driverCannotReadOrCreateInternalDispatchNotes() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ContainerRepository containers = mock(ContainerRepository.class);
        var controller = secured(new ContainerDispatchNoteApplicationService(
                new ContainerDispatchNoteRepositoryCustomImpl(jdbc), containers));
        authenticate(actor("driver", "ROLE_DRIVER"));
        assertThrows(AccessDeniedException.class, () -> controller.list("TEST01", actor("driver", "ROLE_DRIVER")));
        assertThrows(
                AccessDeniedException.class,
                () -> controller.create(
                        "TEST01", new ContainerNoteRequest("OPERATIONS", "Test"), actor("driver", "ROLE_DRIVER")));
        verifyNoInteractions(jdbc, containers);
    }
}
