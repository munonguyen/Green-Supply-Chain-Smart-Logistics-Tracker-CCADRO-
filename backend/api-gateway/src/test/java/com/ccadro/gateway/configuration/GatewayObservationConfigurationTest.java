package com.ccadro.gateway.configuration;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class GatewayObservationConfigurationTest {
    @Test
    void gatewayMetersCannotCollideWithIdentityClientOrExportRequestUrl() {
        var convention = new GatewayObservationConfiguration().safeGatewayObservations();
        assertEquals("gateway.upstream.requests", convention.getName());
        assertEquals(0, convention.getHighCardinalityKeyValues(null).stream().count());
    }
}
