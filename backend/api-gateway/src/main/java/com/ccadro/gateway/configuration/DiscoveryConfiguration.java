package com.ccadro.gateway.configuration;

import com.ccadro.loadbalancer.HealthyInstances;
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClients;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@LoadBalancerClients(defaultConfiguration = HealthyInstances.class)
public class DiscoveryConfiguration {}
