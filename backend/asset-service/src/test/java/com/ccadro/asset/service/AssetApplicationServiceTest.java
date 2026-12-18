package com.ccadro.asset.service;

import static com.ccadro.security.support.TestActors.actor;
import static org.mockito.Mockito.*;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ccadro.asset.dto.response.DriverResponse;
import com.ccadro.asset.entity.enums.ContainerStatus;
import com.ccadro.asset.repository.custom.AssetRepositoryCustomImpl;

class AssetApplicationServiceTest {
    @Test
    void driverCannotChooseAnotherDriverOrIncludeArchivedContainers() {
        var assets = mock(AssetService.class);
        var application = new AssetApplicationService(new AssetRepositoryCustomImpl(mock(JdbcTemplate.class)), assets);
        var owner = UUID.randomUUID();
        var profile = DriverResponse.builder().id(owner).build();
        when(assets.getCurrentDriverProfile("driver", "ROLE_DRIVER")).thenReturn(profile);
        application.getContainers(
                ContainerStatus.AVAILABLE, UUID.randomUUID(), "fixture", true, actor("driver", "ROLE_DRIVER"));
        verify(assets).getAllContainersResponse(ContainerStatus.AVAILABLE, owner, "fixture", false);
    }
}
