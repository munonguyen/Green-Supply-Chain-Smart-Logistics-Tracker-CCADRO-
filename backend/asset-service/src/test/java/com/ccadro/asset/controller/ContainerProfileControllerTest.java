package com.ccadro.asset.controller;

import static com.ccadro.security.support.TestActors.actor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ccadro.asset.dto.request.ContainerProfileUpdateRequest;
import com.ccadro.asset.entity.Container;
import com.ccadro.asset.entity.enums.ContainerStatus;
import com.ccadro.asset.exception.AppException;
import com.ccadro.asset.exception.ErrorCode;
import com.ccadro.asset.mapper.ContainerMapper;
import com.ccadro.asset.repository.ContainerRepository;
import com.ccadro.asset.repository.custom.ContainerProfileRepositoryCustomImpl;
import com.ccadro.asset.service.ContainerControlService;
import com.ccadro.asset.service.ContainerProfileApplicationService;

class ContainerProfileControllerTest {
    final ContainerRepository containers = mock(ContainerRepository.class);
    final ContainerMapper mapper = mock(ContainerMapper.class);
    final ContainerControlService control = mock(ContainerControlService.class);
    final ContainerProfileApplicationService controller = new ContainerProfileApplicationService(
            new ContainerProfileRepositoryCustomImpl(mock(JdbcTemplate.class)), containers, mapper, control);

    private ContainerProfileUpdateRequest request() {
        var request = new ContainerProfileUpdateRequest();
        request.setOwnerName("New owner");
        request.setIsoType("45G1");
        request.setTelematicsModel("Device");
        request.setSealNumber("SEAL");
        request.setPreviousValues(Map.of(
                "responsibleCompanyId",
                "",
                "ownerName",
                "Old owner",
                "isoType",
                "45G1",
                "telematicsModel",
                "Device",
                "sealNumber",
                "SEAL"));
        request.setReason("Đối chiếu hồ sơ");
        return request;
    }

    private Container container(ContainerStatus status) {
        var container = Container.builder()
                .containerCode("TEST01")
                .status(status)
                .ownerName("Old owner")
                .isoType("45G1")
                .telematicsModel("Device")
                .eSealNumber("SEAL")
                .build();
        when(containers.findForControlUpdate("TEST01")).thenReturn(Optional.of(container));
        return container;
    }

    @Test
    void dispatcherCanUpdateProfileWithoutCreatingTelemetry() {
        Container container = container(ContainerStatus.AVAILABLE);
        when(containers.save(container)).thenReturn(container);
        controller.update("TEST01", request(), actor("dispatcher", "ROLE_DISPATCHER"));
        assertEquals("New owner", container.getOwnerName());
        assertNull(container.getLastTelemetryReceivedAt());
        assertNull(container.getLastPositionReceivedAt());
        verify(containers).save(container);
    }

    @Test
    void staleProfileCannotOverwriteAnotherDispatchersChange() {
        Container container = container(ContainerStatus.AVAILABLE);
        container.setOwnerName("Changed by another dispatcher");
        var error = assertThrows(
                AppException.class,
                () -> controller.update("TEST01", request(), actor("dispatcher", "ROLE_DISPATCHER")));
        assertEquals(ErrorCode.CONTAINER_CONTROL_CONFLICT, error.getErrorCode());
        verify(containers, never()).save(any());
    }

    @Test
    void protectedFieldsAreLockedAfterPreparationAndDuringTransit() {
        container(ContainerStatus.ASSIGNED);
        when(control.hasActiveRound("TEST01")).thenReturn(true);
        when(control.isConfirmed("TEST01", "PREPARATION")).thenReturn(true);
        var changedSeal = request();
        changedSeal.setSealNumber("NEW-SEAL");
        assertThrows(
                AppException.class,
                () -> controller.update("TEST01", changedSeal, actor("dispatcher", "ROLE_DISPATCHER")));
        container(ContainerStatus.IN_TRANSIT);
        assertThrows(
                AppException.class,
                () -> controller.update("TEST01", changedSeal, actor("dispatcher", "ROLE_DISPATCHER")));
        verify(containers, never()).save(any());
    }

    @Test
    void dispatcherCanCorrectOwnerDuringTransitWhileSealAndIsoStayLocked() {
        var container = container(ContainerStatus.IN_TRANSIT);
        when(containers.save(container)).thenReturn(container);
        controller.update("TEST01", request(), actor("dispatcher", "ROLE_DISPATCHER"));
        assertEquals("New owner", container.getOwnerName());
        assertEquals("SEAL", container.getESealNumber());
        assertNull(container.getLastTelemetryReceivedAt());
    }

    @Test
    void driverCannotEditContainerConfiguration() {
        var error = assertThrows(
                AppException.class, () -> controller.update("TEST01", request(), actor("driver", "ROLE_DRIVER")));
        assertEquals(ErrorCode.UNAUTHORIZED, error.getErrorCode());
        verifyNoInteractions(containers);
    }
}
