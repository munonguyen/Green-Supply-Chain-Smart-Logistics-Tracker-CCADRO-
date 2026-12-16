package com.ccadro.security;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class IdentityIntrospectionClientTest {
    @Test
    void readsTheLiveIdentityEnvelopeIncludingAdditionalClaims() {
        var builder = RestClient.builder().baseUrl("http://identity.test");
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://identity.test/api/v1/auth/introspect"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("{\"token\":\"fixture\"}"))
                .andRespond(withSuccess(
                        """
                {"code":1000,"message":"Success","result":{"valid":true,"username":"alice",
                  "scope":"ROLE_CUSTOMER","customerId":"QA-A","futureClaim":"compatible"}}
                """,
                        MediaType.APPLICATION_JSON));
        var actor = ServiceActor.from(new IdentityIntrospectionClient(builder.build()).introspect("fixture"));
        assertEquals("alice", actor.username());
        assertEquals("QA-A", actor.customerId());
        assertTrue(actor.hasRole("CUSTOMER"));
        assertEquals("", actor.email());
        server.verify();
    }

    @Test
    void acceptsTheMinimalIntrospectionEnvelope() {
        var builder = RestClient.builder().baseUrl("http://identity.test");
        var server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://identity.test/api/v1/auth/introspect"))
                .andRespond(withSuccess(
                        "{\"result\":{\"valid\":true,\"username\":\"alice\",\"scope\":\"ROLE_CUSTOMER\"}}",
                        MediaType.APPLICATION_JSON));
        assertTrue(new IdentityIntrospectionClient(builder.build())
                .introspect("fixture")
                .valid());
        server.verify();
    }
}
