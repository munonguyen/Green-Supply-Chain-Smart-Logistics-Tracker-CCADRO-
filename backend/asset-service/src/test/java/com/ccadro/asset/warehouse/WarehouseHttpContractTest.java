package com.ccadro.asset.warehouse;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.ccadro.asset.exception.GlobalExceptionHandler;

class WarehouseHttpContractTest {
    @Test
    void missingSourceSignatureAndMalformedBodyAreClientErrors() throws Exception {
        var service = mock(WarehouseService.class);
        var http = MockMvcBuilders.standaloneSetup(new WarehouseController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        http.perform(post("/api/v1/assets/warehouses/QA/external-releases")
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isBadRequest());
        http.perform(post("/api/v1/assets/warehouses")
                        .contentType("application/json")
                        .content("{"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
}
