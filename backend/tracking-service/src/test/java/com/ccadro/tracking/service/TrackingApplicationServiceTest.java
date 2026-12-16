package com.ccadro.tracking.service;

import static com.ccadro.security.support.TestActors.actor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.lang.reflect.InvocationTargetException;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.ccadro.security.ServiceActor;
import com.ccadro.tracking.dto.response.RerouteProposalResponse;
import com.ccadro.tracking.exception.AppException;
import com.ccadro.tracking.exception.ErrorCode;
import com.ccadro.tracking.mapper.TrackingMapper;

class TrackingApplicationServiceTest {
    final TrackingService tracking = mock(TrackingService.class);
    final TrackingMapper mapper = mock(TrackingMapper.class);
    final DriverTripAccess access = mock(DriverTripAccess.class);
    final TrackingApplicationService service = new TrackingApplicationService(tracking, mapper, access);
    final ServiceActor driver = actor("driver", "ROLE_DRIVER");

    @BeforeEach
    void setup() {
        when(access.isDriver(driver.scope())).thenReturn(true);
    }

    @Test
    void driverCannotSelectAnotherDriverOrIncludeArchivedTrips() {
        UUID own = UUID.randomUUID();
        when(access.resolve(driver.username())).thenReturn(own);
        service.getAllTrips("fixture", true, UUID.randomUUID(), driver);
        verify(tracking).getAllTrips("fixture", false, own);
    }

    @Test
    void fleetQueryUsesTheVerifiedDriver() {
        UUID own = UUID.randomUUID();
        when(access.resolve(driver.username())).thenReturn(own);
        service.getLiveFleetTelemetry(null, "fixture", UUID.randomUUID(), driver);
        verify(tracking).getLiveFleetTelemetry(null, "fixture", own);
    }

    @ParameterizedTest
    @ValueSource(strings = {"getTrip", "getLiveTripTelemetry", "getTelemetryHistory", "getAlerts", "getProposals"})
    void foreignTripsAreRejectedBeforeReadingData(String operation) throws Exception {
        UUID foreign = UUID.randomUUID();
        doThrow(new AppException(ErrorCode.UNAUTHORIZED)).when(access).requireOwner(foreign, driver.username());
        var method = TrackingApplicationService.class.getMethod(operation, UUID.class, ServiceActor.class);
        var error = assertThrows(InvocationTargetException.class, () -> method.invoke(service, foreign, driver));
        assertInstanceOf(AppException.class, error.getCause());
        verifyNoInteractions(tracking, mapper);
    }

    @Test
    void rerouteKeepsTheProposalAndExistingSuccessMessage() {
        UUID trip = UUID.randomUUID();
        var proposal = mock(RerouteProposalResponse.class);
        when(tracking.calculateRoadReroute(trip)).thenReturn(Optional.of(proposal));
        var result = service.calculateRoadReroute(trip);
        assertSame(proposal, result.proposal());
        assertEquals("Đã tính đề xuất từ đường thực", result.message());
    }

    @Test
    void noRerouteKeepsTheNullPayloadAndExistingMessage() {
        UUID trip = UUID.randomUUID();
        when(tracking.calculateRoadReroute(trip)).thenReturn(Optional.empty());
        var result = service.calculateRoadReroute(trip);
        assertNull(result.proposal());
        assertEquals("Chưa có phương án đạt ngưỡng lợi ích hoặc chuyến chưa chạy", result.message());
    }
}
