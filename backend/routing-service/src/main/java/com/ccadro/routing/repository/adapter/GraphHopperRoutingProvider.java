package com.ccadro.routing.repository.adapter;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.ccadro.routing.entity.*;

@Component("graphHopperRoutingProvider")
@lombok.RequiredArgsConstructor
public class GraphHopperRoutingProvider implements RoutingProvider {

    private static final Logger log = LoggerFactory.getLogger(GraphHopperRoutingProvider.class);
    private final MockRoutingProvider fallbackMockProvider;

    @Override
    public String getProviderName() {
        return "GRAPHHOPPER";
    }

    @Override
    public List<RouteCandidateData> getRoutes(RouteRequest request) {
        log.info("Requesting routes from GraphHopper adapter (delegating to fallback mock)");
        return fallbackMockProvider.getRoutes(request);
    }
}
