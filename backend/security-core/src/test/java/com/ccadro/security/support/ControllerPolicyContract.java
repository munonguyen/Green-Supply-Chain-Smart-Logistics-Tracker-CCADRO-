package com.ccadro.security.support;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

import java.io.InputStream;
import java.lang.reflect.*;
import java.util.*;

import org.aopalliance.intercept.MethodInvocation;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.access.expression.method.DefaultMethodSecurityExpressionHandler;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.bind.annotation.*;

import com.ccadro.security.ServiceActor;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Baseline Gateway roles are a ceiling, not a replacement for record ownership/domain checks. */
public abstract class ControllerPolicyContract {
    protected abstract String baselineResource();

    @Test
    void endpointAnnotationsCannotWidenTheBaselineRolesOrUseIdentityHeaders() throws Exception {
        var mapper = new ObjectMapper();
        try (InputStream stream = getClass().getResourceAsStream(baselineResource())) {
            assertNotNull(stream);
            var rows = mapper.readTree(stream);
            Set<String> expectedRoutes = new HashSet<>();
            Set<Class<?>> controllers = new HashSet<>();
            for (var row : rows) {
                expectedRoutes.add(row.path("className").asText() + "#"
                        + row.path("method").asText() + " " + row.path("verb").asText() + " "
                        + row.path("path").asText());
                controllers.add(Class.forName(row.path("className").asText()));
            }
            Set<String> actualRoutes = new HashSet<>();
            for (Class<?> controller : controllers) {
                var root = AnnotatedElementUtils.findMergedAnnotation(controller, RequestMapping.class);
                for (Method method : controller.getDeclaredMethods()) {
                    var mapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
                    if (mapping == null) continue;
                    for (String prefix : paths(root))
                        for (String path : paths(mapping))
                            for (var verb : mapping.method()) {
                                actualRoutes.add(controller.getName() + "#" + method.getName() + " " + verb.name() + " "
                                        + prefix + path);
                            }
                }
            }
            assertEquals(
                    expectedRoutes, actualRoutes, "Baseline must cover every actual Spring route, including aliases");
            var targets = new HashMap<Class<?>, Object>();
            var handler = new DefaultMethodSecurityExpressionHandler();
            String[] roles = {
                "ADMIN",
                "CUSTOMER",
                "DRIVER",
                "OPERATOR",
                "REVIEWER",
                "DISPATCHER",
                "SAFETY_MANAGER",
                "ESG_AUDITOR",
                "HUB_MANAGER",
                "HUB_SHIPPER",
                "HUB_AUDITOR",
                "SHIPPER",
                "ADMINISTRATOR",
                "REVIEWER_FAKE"
            };
            for (var row : rows) {
                Class<?> type = Class.forName(row.path("className").asText());
                Method method = Arrays.stream(type.getDeclaredMethods())
                        .filter(m -> m.getName().equals(row.path("method").asText())
                                && AnnotatedElementUtils.hasAnnotation(m, RequestMapping.class))
                        .findFirst()
                        .orElseThrow();
                PreAuthorize annotation = AnnotatedElementUtils.findMergedAnnotation(method, PreAuthorize.class);
                if (annotation == null)
                    annotation = AnnotatedElementUtils.findMergedAnnotation(type, PreAuthorize.class);
                assertNotNull(annotation, type + "." + method.getName());
                for (var parameter : method.getParameters()) {
                    var header = parameter.getAnnotation(RequestHeader.class);
                    if (header != null)
                        assertFalse(
                                (header.name() + header.value()).toLowerCase().contains("x-auth-"), method.toString());
                }
                if (row.path("publicIngress").asBoolean()) continue;
                Set<String> baseline = new HashSet<>();
                row.path("gatewayRoles").forEach(value -> baseline.add(value.asText()));
                Object target = targets.computeIfAbsent(type, ControllerPolicyContract::mockController);
                for (String role : roles) {
                    var actor = new ServiceActor(
                            "actor",
                            "a@example.test",
                            "QA-A",
                            Set.of("ROLE_" + role),
                            "HUB-A",
                            "SHIPPER-A",
                            "sid",
                            false);
                    var auth = UsernamePasswordAuthenticationToken.authenticated(
                            actor, null, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
                    Object[] arguments = Arrays.stream(method.getParameters())
                            .map(p -> p.getType() == String.class
                                    ? "QA-A"
                                    : p.getType() == ServiceActor.class
                                            ? actor
                                            : p.getType() == boolean.class
                                                    ? false
                                                    : p.getType() == int.class ? 0 : null)
                            .toArray();
                    var invocation = new MethodInvocation() {
                        public Method getMethod() {
                            return method;
                        }

                        public Object[] getArguments() {
                            return arguments;
                        }

                        public Object proceed() {
                            throw new UnsupportedOperationException();
                        }

                        public Object getThis() {
                            return target;
                        }

                        public AccessibleObject getStaticPart() {
                            return method;
                        }
                    };
                    var context = handler.createEvaluationContext(() -> auth, invocation);
                    Boolean allowed = handler.getExpressionParser()
                            .parseExpression(annotation.value())
                            .getValue(context, Boolean.class);
                    if (Boolean.TRUE.equals(allowed))
                        assertTrue(
                                baseline.contains(role),
                                role + " gained access to " + row.path("path").asText());
                }
            }
        }
    }

    private static Object mockController(Class<?> type) {
        return mock(type);
    }

    private static String[] paths(RequestMapping mapping) {
        if (mapping == null) return new String[] {""};
        if (mapping.path().length > 0) return mapping.path();
        return mapping.value().length > 0 ? mapping.value() : new String[] {""};
    }
}
