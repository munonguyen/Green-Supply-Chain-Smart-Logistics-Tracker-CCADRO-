package com.ccadro.asset.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.asset.entity.Driver;
import com.ccadro.asset.entity.enums.DriverStatus;
import com.ccadro.asset.repository.DriverRepository;

class DriverDutyAccessTest {
    private final DriverRepository drivers = mock(DriverRepository.class);
    private final DriverService service = mock(DriverService.class);
    private final DriverDutyAccess access = new DriverDutyAccess(drivers, service);
    private final UUID id = UUID.randomUUID();

    private void driver(DriverStatus status) {
        var driver = new Driver();
        driver.setAccountUsername("owner");
        driver.setStatus(status);
        when(drivers.findForAssignment(id)).thenReturn(Optional.of(driver));
    }

    @Test
    void cannotChangeAnotherDriversDutyOrForgeRoleSubstring() {
        driver(DriverStatus.AVAILABLE);
        assertEquals(
                403,
                assertThrows(
                                ResponseStatusException.class,
                                () -> access.change(id, DriverStatus.INACTIVE, "other", "ROLE_DRIVER"))
                        .getStatusCode()
                        .value());
        assertThrows(
                ResponseStatusException.class,
                () -> access.change(id, DriverStatus.INACTIVE, "owner", "ROLE_DRIVER_FAKE"));
        verifyNoInteractions(service);
    }

    @Test
    void ownFreeDutyCanChangeButDispatchStatusCannotBeSet() {
        driver(DriverStatus.AVAILABLE);
        access.change(id, DriverStatus.INACTIVE, "owner", "ROLE_DRIVER");
        verify(service).updateDriverStatus(id, DriverStatus.INACTIVE);
        assertThrows(
                ResponseStatusException.class, () -> access.change(id, DriverStatus.ASSIGNED, "owner", "ROLE_DRIVER"));
    }

    @Test
    void evenStaffCannotFreeBusyDriverOrDriverWithOpenTrip() {
        driver(DriverStatus.ON_TRIP);
        assertThrows(
                ResponseStatusException.class, () -> access.change(id, DriverStatus.AVAILABLE, "admin", "ROLE_ADMIN"));
        driver(DriverStatus.AVAILABLE);
        when(drivers.countOpenTrips(id)).thenReturn(1L);
        assertThrows(
                ResponseStatusException.class, () -> access.change(id, DriverStatus.INACTIVE, "owner", "ROLE_DRIVER"));
        verifyNoInteractions(service);
    }
}
