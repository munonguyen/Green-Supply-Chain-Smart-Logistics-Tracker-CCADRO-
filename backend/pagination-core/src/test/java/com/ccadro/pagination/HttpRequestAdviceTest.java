package com.ccadro.pagination;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;

class HttpRequestAdviceTest {
    @RestController
    static class Endpoint {
        @PostMapping(value = "/body", consumes = "application/json")
        Object body(@RequestBody java.util.Map<String, Object> value) {
            return value;
        }

        @GetMapping("/header")
        String header(@RequestHeader("X-Test") String value) {
            return value;
        }
    }

    @Test
    void protocolErrorsPreserveStatusHeadersAndSafeBody() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new Endpoint())
                .setControllerAdvice(new HttpRequestAdvice())
                .build();
        mvc.perform(get("/body")).andExpect(status().isMethodNotAllowed()).andExpect(header().string("Allow", "POST"));
        mvc.perform(post("/body").contentType(MediaType.TEXT_PLAIN).content("private malformed content"))
                .andExpect(status().isUnsupportedMediaType());
        mvc.perform(post("/body").contentType(MediaType.APPLICATION_JSON).content("{private malformed content"))
                .andExpect(status().isBadRequest())
                .andExpect(
                        content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("private"))));
        mvc.perform(get("/header")).andExpect(status().isBadRequest());
        mvc.perform(get("/unknown")).andExpect(status().isNotFound());
    }

    @Test
    void sqlIntegrityAndRetryableInfrastructureErrorsHaveDifferentStatuses() {
        var advice = new PageRequestAdvice();
        assertEquals(
                409,
                advice.database(new org.springframework.dao.DataIntegrityViolationException("private SQL"))
                        .getStatusCode()
                        .value());
        var busy = advice.database(
                new org.springframework.transaction.CannotCreateTransactionException("private endpoint"));
        assertEquals(503, busy.getStatusCode().value());
        assertEquals("1", busy.getHeaders().getFirst("Retry-After"));
        assertEquals(
                500,
                advice.database(new org.springframework.dao.InvalidDataAccessResourceUsageException("private SQL"))
                        .getStatusCode()
                        .value());
    }
}
