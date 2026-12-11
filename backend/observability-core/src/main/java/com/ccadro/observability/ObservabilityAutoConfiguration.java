package com.ccadro.observability;

import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.*;
import org.springframework.context.annotation.*;

@AutoConfiguration(
    afterName = {
      "org.springframework.boot.micrometer.tracing.autoconfigure.MicrometerTracingAutoConfiguration",
      "org.springframework.boot.micrometer.tracing.opentelemetry.autoconfigure.OpenTelemetryTracingAutoConfiguration"
    })
public class ObservabilityAutoConfiguration {
  @Bean
  @ConditionalOnMissingBean
  @ConditionalOnBean({Tracer.class, Propagator.class})
  public TraceCarrier traceCarrier(Tracer tracer, Propagator propagator) {
    return new TraceCarrier(tracer, propagator);
  }

  @Configuration(proxyBeanMethods = false)
  @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
  @ConditionalOnBean(Tracer.class)
  public static class ServletTraceConfiguration {
    @Bean
    public org.springframework.boot.web.servlet.FilterRegistrationBean<RequestTraceFilter>
        traceResponseFilter(Tracer tracer) {
      var bean =
          new org.springframework.boot.web.servlet.FilterRegistrationBean<>(
              new RequestTraceFilter(tracer));
      bean.setOrder(org.springframework.core.Ordered.LOWEST_PRECEDENCE - 20);
      return bean;
    }
  }

  @Configuration(proxyBeanMethods = false)
  @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.REACTIVE)
  @ConditionalOnBean(Tracer.class)
  public static class ReactiveTraceConfiguration {
    @Bean
    public ReactiveTraceFilter reactiveTraceFilter(Tracer tracer) {
      return new ReactiveTraceFilter(tracer);
    }
  }
}
