package com.ccadro.gateway.configuration;

import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClients;
import org.springframework.context.annotation.Configuration;

import com.ccadro.loadbalancer.HealthyInstances;

@Configuration(proxyBeanMethods = false)
@LoadBalancerClients(defaultConfiguration = HealthyInstances.class)
public class DiscoveryConfiguration {}
