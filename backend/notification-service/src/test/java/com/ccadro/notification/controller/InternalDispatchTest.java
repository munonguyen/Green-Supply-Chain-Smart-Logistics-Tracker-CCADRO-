package com.ccadro.notification.controller;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.*;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import com.ccadro.notification.event.EmergencyNotificationEvent;
import com.ccadro.notification.service.*;
import com.ccadro.security.*;
import com.fasterxml.jackson.databind.ObjectMapper;

@SpringJUnitConfig(InternalDispatchTest.Config.class)
@WebAppConfiguration
@TestPropertySource(
        properties = {"spring.application.name=notification-service", "CCADRO_INTERNAL_TOKEN=fixture-secret"})
class InternalDispatchTest {
    @Autowired
    WebApplicationContext context;

    @Autowired
    EmergencyNotificationService service;

    @Autowired
    @org.springframework.beans.factory.annotation.Qualifier("mockIdentity")
    IdentityIntrospectionClient identity;

    MockMvc mvc;

    @BeforeEach
    void setup() {
        reset(service, identity);
        mvc = webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    void onlyTheVerifiedInternalCredentialCanDispatch() throws Exception {
        String json = "{\"eventType\":\"INCIDENT\",\"title\":\"Fixture\",\"message\":\"Test alert\"}";
        mvc.perform(post("/api/v1/notifications/dispatch")
                        .contentType("application/json")
                        .content(json))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/notifications/dispatch")
                        .header("X-Internal-Token", "wrong")
                        .contentType("application/json")
                        .content(json))
                .andExpect(status().isUnauthorized());
        when(identity.introspect("admin"))
                .thenReturn(new IdentityIntrospectionClient.Claims(
                        true, "admin", "ROLE_ADMIN", null, null, null, null, "sid"));
        mvc.perform(post("/api/v1/notifications/dispatch")
                        .header("Authorization", "Bearer admin")
                        .contentType("application/json")
                        .content(json))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);
        mvc.perform(post("/api/v1/notifications/dispatch")
                        .header("X-Internal-Token", "fixture-secret")
                        .contentType("application/json")
                        .content(json))
                .andExpect(status().isCreated());
        verify(service).dispatchEmergencyNotification(any(EmergencyNotificationEvent.class));
    }

    @Configuration
    @EnableWebMvc
    @Import({ServiceSecurityAutoConfiguration.class, EmergencyNotificationController.class})
    static class Config {
        @Bean
        ObjectMapper json() {
            return new ObjectMapper().findAndRegisterModules();
        }

        @Bean
        @Primary
        IdentityIntrospectionClient mockIdentity() {
            return mock(IdentityIntrospectionClient.class);
        }

        @Bean
        EmergencyNotificationService service() {
            return mock(EmergencyNotificationService.class);
        }

        @Bean
        TransactionalEmailService email() {
            return mock(TransactionalEmailService.class);
        }
    }
}
