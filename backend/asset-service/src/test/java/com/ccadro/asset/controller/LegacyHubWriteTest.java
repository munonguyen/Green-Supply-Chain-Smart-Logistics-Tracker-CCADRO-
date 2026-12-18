package com.ccadro.asset.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.asset.service.AssetService;

class LegacyHubWriteTest {
    @Test
    void legacyWritesCannotBypassCanonicalHubGuards() {
        var service = mock(AssetService.class);
        var controller = new AssetController(
                mock(com.ccadro.asset.service.AssetApplicationService.class),
                service,
                mock(com.ccadro.asset.service.DriverDutyAccess.class),
                mock(com.ccadro.asset.service.DriverDispatchEligibility.class));
        for (Runnable command : List.<Runnable>of(
                () -> controller.autoDispatchByProximity("H", "C"),
                () -> controller.assignManifestItemToShipper("I", null),
                () -> controller.updateManifestItemStatus("I", null),
                () -> controller.softDeleteManifestItem("I"),
                () -> controller.restoreManifestItem("I"))) {
            assertEquals(
                    410,
                    assertThrows(ResponseStatusException.class, command::run)
                            .getStatusCode()
                            .value());
        }
        verifyNoInteractions(service);
    }
}
