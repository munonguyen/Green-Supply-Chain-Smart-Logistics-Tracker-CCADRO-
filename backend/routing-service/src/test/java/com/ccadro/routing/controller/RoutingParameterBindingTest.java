package com.ccadro.routing.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.ccadro.routing.service.RoutingService;

class RoutingParameterBindingTest {
    final RoutingService service = mock(RoutingService.class);
    final UUID shipment = UUID.randomUUID();
    final org.springframework.test.web.servlet.MockMvc mvc =
            standaloneSetup(new RoutingController(service)).build();

    @Test
    void missingWeightsUseTheExistingDefaults() throws Exception {
        mvc.perform(post("/api/v1/routing/calculate/" + shipment)).andExpect(status().isOk());
        verify(service).calculateRoutesForShipment(shipment, .50, .30, .20);
    }

    @Test
    void emptyWeightParametersAlsoUseTheDefaults() throws Exception {
        mvc.perform(post("/api/v1/routing/calculate/" + shipment)
                        .param("weightEmission", " ")
                        .param("weightDuration", "")
                        .param("weightDistance", ""))
                .andExpect(status().isOk());
        verify(service).calculateRoutesForShipment(shipment, .50, .30, .20);
    }

    @Test
    void declaredWeightsArePreserved() throws Exception {
        mvc.perform(post("/api/v1/routing/calculate/" + shipment)
                        .param("weightEmission", "0.60")
                        .param("weightDistance", "0.10"))
                .andExpect(status().isOk());
        verify(service).calculateRoutesForShipment(shipment, .60, .30, .10);
    }

    @Test
    void malformedWeightCannotReachTheRoutingService() throws Exception {
        mvc.perform(post("/api/v1/routing/calculate/" + shipment).param("weightEmission", "NaN"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
}
