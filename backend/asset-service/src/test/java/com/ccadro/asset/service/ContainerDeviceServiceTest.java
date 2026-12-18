package com.ccadro.asset.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.test.util.ReflectionTestUtils;

import com.ccadro.asset.dto.request.ContainerTelemetryUpdateRequest;
import com.ccadro.asset.entity.Container;
import com.ccadro.asset.entity.enums.ContainerStatus;
import com.ccadro.asset.exception.AppException;
import com.ccadro.asset.exception.ErrorCode;
import com.ccadro.asset.repository.ContainerRepository;
import com.ccadro.asset.repository.custom.ContainerDeviceRepositoryCustomImpl;
import com.fasterxml.jackson.databind.ObjectMapper;

class ContainerDeviceServiceTest {
    @Test
    void configuringDeviceDuringTransitStoresOnlyKeyHashAndDoesNotInventGps() {
        var jdbc = mock(JdbcTemplate.class);
        var containers = mock(ContainerRepository.class);
        var telemetry = mock(ContainerService.class);
        var container = Container.builder()
                .containerCode("TEST01")
                .status(ContainerStatus.IN_TRANSIT)
                .build();
        when(containers.findForControlUpdate("TEST01")).thenReturn(Optional.of(container));
        when(containers.findByContainerCode("TEST01")).thenReturn(Optional.of(container));
        when(containers.findForControlUpdate("TEST01")).thenReturn(Optional.of(container));
        var service = new ContainerDeviceService(
                new ContainerDeviceRepositoryCustomImpl(jdbc), containers, telemetry, new ObjectMapper());
        var result = service.configure(
                "TEST01", new ContainerDeviceService.Configure("IMEI001", "GPS", "Đối soát"), "dispatcher");
        assertNotNull(result.deviceKey());
        assertTrue(result.deviceKey().length() >= 40);
        var hash = ArgumentCaptor.forClass(String.class);
        verify(jdbc)
                .update(
                        contains("INSERT INTO container_device_connection"),
                        eq("TEST01"),
                        eq("IMEI001"),
                        eq("GPS"),
                        hash.capture(),
                        eq("dispatcher"));
        assertNotEquals(result.deviceKey(), hash.getValue());
        assertEquals(64, hash.getValue().length());
        assertNull(container.getLastTelemetryReceivedAt());
        verifyNoInteractions(telemetry);
    }

    @Test
    void devicePacketCarriesObservedAtIntoContainerPosition() {
        var jdbc = mock(JdbcTemplate.class);
        var containers = mock(ContainerRepository.class);
        var telemetry = mock(ContainerService.class);
        var container = Container.builder()
                .containerCode("TEST01")
                .status(ContainerStatus.IN_TRANSIT)
                .build();
        when(containers.findByContainerCode("TEST01")).thenReturn(Optional.of(container));
        when(containers.findForControlUpdate("TEST01")).thenReturn(Optional.of(container));
        var service = new ContainerDeviceService(
                new ContainerDeviceRepositoryCustomImpl(jdbc),
                containers,
                telemetry,
                new ObjectMapper().findAndRegisterModules());
        var keyHash = ReflectionTestUtils.invokeMethod(service, "hash", "device-key");
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenAnswer(invocation -> {
            String sql = invocation.getArgument(0);
            if (sql.contains("SELECT container_code FROM container_device_connection")) return List.of("TEST01");
            if (sql.contains("SELECT key_hash FROM container_device_connection")) return List.of(keyHash);
            if (sql.contains("SELECT container_code,device_id,payload")) return List.of();
            if (sql.contains("SELECT last_observed_at FROM container_device_connection"))
                return List.of(Optional.empty());
            return List.of();
        });
        var observed = Instant.now().minusSeconds(30);
        var packet = new ContainerDeviceService.Packet(
                UUID.randomUUID(),
                observed,
                BigDecimal.valueOf(10.8),
                BigDecimal.valueOf(106.7),
                BigDecimal.valueOf(32),
                BigDecimal.valueOf(-18.2),
                BigDecimal.valueOf(-17.8),
                BigDecimal.valueOf(-18.0),
                "OK",
                BigDecimal.valueOf(62),
                BigDecimal.valueOf(0.8),
                94,
                "SEALED",
                100);
        assertDoesNotThrow(() -> service.receive("IMEI001", "device-key", packet));
        var reqCaptor = ArgumentCaptor.forClass(ContainerTelemetryUpdateRequest.class);
        verify(telemetry).updateTelemetry(eq("TEST01"), reqCaptor.capture(), eq(observed));
        assertEquals(BigDecimal.valueOf(-18.2), reqCaptor.getValue().getSupplyAirTempC());
        assertEquals("SEALED", reqCaptor.getValue().getESealStatus());
        assertEquals(94, reqCaptor.getValue().getBatteryPct());
    }

    @Test
    void missingDeviceCredentialCannotWriteGps() {
        var jdbc = mock(JdbcTemplate.class);
        var containers = mock(ContainerRepository.class);
        var telemetry = mock(ContainerService.class);
        var service = new ContainerDeviceService(
                new ContainerDeviceRepositoryCustomImpl(jdbc), containers, telemetry, new ObjectMapper());
        var error = assertThrows(AppException.class, () -> service.receive("IMEI001", null, null));
        assertEquals(ErrorCode.UNAUTHENTICATED, error.getErrorCode());
        verifyNoInteractions(containers, telemetry);
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }
}
