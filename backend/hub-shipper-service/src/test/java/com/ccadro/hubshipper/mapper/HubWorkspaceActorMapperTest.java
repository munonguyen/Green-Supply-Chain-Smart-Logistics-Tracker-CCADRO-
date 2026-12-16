package com.ccadro.hubshipper.mapper;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Set;

import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import com.ccadro.security.ServiceActor;

class HubWorkspaceActorMapperTest {
    @Test
    void contextKeepsTheVerifiedHubShipperAndCompleteAuthoritySet() {
        var caller = new ServiceActor(
                "driver",
                "fixture@example.test",
                "",
                Set.of("ROLE_DRIVER", "HUB_READ"),
                "HUB-A",
                "SHIPPER-A",
                "session",
                false);
        var result = Mappers.getMapper(HubWorkspaceMapper.class).authContext(caller);
        assertEquals(caller.username(), result.username());
        assertEquals(caller.scope(), result.scope());
        assertEquals(caller.hubCode(), result.assignedHubCode());
        assertEquals(caller.shipperCode(), result.assignedShipperCode());
    }
}
