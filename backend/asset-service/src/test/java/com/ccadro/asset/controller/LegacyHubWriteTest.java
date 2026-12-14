package com.ccadro.asset.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.ccadro.asset.service.AssetService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class LegacyHubWriteTest {
  @Test
  void legacyWritesCannotBypassCanonicalHubGuards() {
    var service = mock(AssetService.class);
    var controller =
        new AssetController(
            service,
            mock(com.ccadro.asset.service.DriverDutyAccess.class),
            mock(com.ccadro.asset.service.DriverDispatchEligibility.class),
            mock(org.springframework.jdbc.core.JdbcTemplate.class));
    for (Runnable command :
        List.<Runnable>of(
            () -> controller.autoDispatchByProximity("H", "C"),
            () -> controller.assignManifestItemToShipper("I", null),
            () -> controller.updateManifestItemStatus("I", null),
            () -> controller.softDeleteManifestItem("I", "actor"),
            () -> controller.restoreManifestItem("I"))) {
      assertEquals(
          410, assertThrows(ResponseStatusException.class, command::run).getStatusCode().value());
    }
    verifyNoInteractions(service);
  }
}
