package com.ccadro.routing.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.*;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;

import com.ccadro.routing.configuration.CcadroProperties;
import com.ccadro.routing.dto.*;
import com.ccadro.routing.dto.request.RoutePlanRequest;
import com.ccadro.routing.entity.*;
import com.ccadro.routing.mapper.RoutingMapper;
import com.ccadro.routing.repository.RouteCandidateRepository;
import com.ccadro.routing.repository.httpclient.ShipmentClient;

class MinimumFuelRouteTest {
    @Test
    void longerRouteWithLessPredictedFuelWinsWhenFuelIsTheObjective() {
        var repo = mock(RouteCandidateRepository.class);
        var shipmentClient = mock(ShipmentClient.class);
        var context = mock(ApplicationContext.class);
        var mapper = mock(RoutingMapper.class);
        var energy = mock(RouteEnergyProfiles.class);
        var provider = mock(RoutingProvider.class);
        var config = new CcadroProperties();
        config.getRouting().setProvider("tomtom");
        config.getCarbon().setFuelKgCo2PerLiter(2.7);
        var service = new RoutePlanningService(
                repo,
                shipmentClient,
                config,
                context,
                mapper,
                mock(TrafficProvider.class),
                mock(WeatherProvider.class),
                energy);
        var id = UUID.randomUUID();
        var shipment = new ShipmentDto();
        shipment.setOriginLatitude(10.7);
        shipment.setOriginLongitude(106.7);
        shipment.setDestinationLatitude(10.9);
        shipment.setDestinationLongitude(106.9);
        shipment.setCargoWeightTons(BigDecimal.TEN);
        when(shipmentClient.getShipmentById(id))
                .thenReturn(ApiResponse.<ShipmentDto>builder().result(shipment).build());
        when(context.getBean("tomTomRoutingProvider", RoutingProvider.class)).thenReturn(provider);
        var shortRoute = new RouteCandidateData();
        shortRoute.setCandidateName("short-jammed");
        shortRoute.setProviderName("TOMTOM");
        shortRoute.setDistanceMeters(new BigDecimal("50000"));
        shortRoute.setDurationSeconds(new BigDecimal("8000"));
        shortRoute.setEstimatedFuelLiters(new BigDecimal("31"));
        var longRoute = new RouteCandidateData();
        longRoute.setCandidateName("long-free");
        longRoute.setProviderName("TOMTOM");
        longRoute.setDistanceMeters(new BigDecimal("60000"));
        longRoute.setDurationSeconds(new BigDecimal("5000"));
        longRoute.setEstimatedFuelLiters(new BigDecimal("25"));
        when(provider.getRoutes(any())).thenReturn(List.of(shortRoute, longRoute));
        when(mapper.toEntity(any())).thenAnswer(i -> {
            var d = (RouteCandidateData) i.getArgument(0);
            var c = new RouteCandidate();
            c.setCandidateName(d.getCandidateName());
            c.setProviderName(d.getProviderName());
            c.setDistanceMeters(d.getDistanceMeters());
            c.setDurationSeconds(d.getDurationSeconds());
            return c;
        });
        when(repo.saveAll(any())).thenAnswer(i -> i.getArgument(0));
        when(mapper.toResponseList(any())).thenAnswer(i -> {
            List<RouteCandidate> rows = i.getArgument(0);
            assertEquals("long-free", rows.get(0).getCandidateName());
            assertEquals(new BigDecimal("25"), rows.get(0).getEstimatedFuelLiters());
            return List.of();
        });
        service.planRoutes(RoutePlanRequest.builder()
                .shipmentId(id)
                .vehicleId(UUID.randomUUID())
                .objective("MIN_FUEL")
                .build());
        verify(mapper).toResponseList(any());
    }

    @Test
    void unobservedTrafficDoesNotBecomeAFuelOptimalityClaim() {
        var repo = mock(RouteCandidateRepository.class);
        var shipmentClient = mock(ShipmentClient.class);
        var context = mock(ApplicationContext.class);
        var mapper = mock(RoutingMapper.class);
        var energy = mock(RouteEnergyProfiles.class);
        var provider = mock(RoutingProvider.class);
        var config = new CcadroProperties();
        config.getRouting().setProvider("osrm");
        var service = new RoutePlanningService(
                repo,
                shipmentClient,
                config,
                context,
                mapper,
                mock(TrafficProvider.class),
                mock(WeatherProvider.class),
                energy);
        UUID id = UUID.randomUUID();
        var s = new ShipmentDto();
        s.setOriginLatitude(10.7);
        s.setOriginLongitude(106.7);
        s.setDestinationLatitude(10.9);
        s.setDestinationLongitude(106.9);
        s.setCargoWeightTons(BigDecimal.TEN);
        when(shipmentClient.getShipmentById(id))
                .thenReturn(ApiResponse.<ShipmentDto>builder().result(s).build());
        when(context.containsBean("osrmRoutingProvider")).thenReturn(true);
        when(context.getBean("osrmRoutingProvider", RoutingProvider.class)).thenReturn(provider);
        var route = new RouteCandidateData();
        route.setProviderName("OSRM");
        when(provider.getRoutes(any())).thenReturn(List.of(route));
        assertThrows(
                com.ccadro.routing.exception.AppException.class,
                () -> service.planRoutes(RoutePlanRequest.builder()
                        .shipmentId(id)
                        .vehicleId(UUID.randomUUID())
                        .objective("MIN_FUEL")
                        .build()));
        verify(repo, never()).saveAll(any());
    }
}
