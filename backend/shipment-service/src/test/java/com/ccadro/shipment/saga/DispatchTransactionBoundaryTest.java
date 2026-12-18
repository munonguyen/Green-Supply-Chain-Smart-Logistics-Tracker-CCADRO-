package com.ccadro.shipment.saga;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import com.ccadro.security.InternalRestClientFactory;
import com.ccadro.shipment.dto.request.DispatchOrderRequest;
import com.ccadro.shipment.entity.DispatchOrder;
import com.ccadro.shipment.entity.SagaStateLog;
import com.ccadro.shipment.entity.Shipment;
import com.ccadro.shipment.exception.AppException;
import com.ccadro.shipment.mapper.DispatchOrderMapper;
import com.ccadro.shipment.repository.DispatchOrderRepository;
import com.ccadro.shipment.repository.OutboxEventRepository;
import com.ccadro.shipment.repository.SagaStateLogRepository;
import com.ccadro.shipment.repository.ShipmentRepository;
import com.ccadro.shipment.repository.custom.TripDispatchSagaOrchestratorRepositoryCustomImpl;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;

class DispatchTransactionBoundaryTest {
    @Test
    void uncertainTrackingResponseRetainsReservationAndExplicitResumeDoesNotReserveTwice() throws Exception {
        var shipments = mock(ShipmentRepository.class);
        var orders = mock(DispatchOrderRepository.class);
        var sagas = mock(SagaStateLogRepository.class);
        var outbox = mock(OutboxEventRepository.class);
        var reservation = mock(DispatchReservation.class);
        var mapper = mock(DispatchOrderMapper.class);
        var manager = mock(PlatformTransactionManager.class);
        AtomicInteger commits = new AtomicInteger(),
                calls = new AtomicInteger(),
                firstTrackingCommit = new AtomicInteger();
        when(manager.getTransaction(any())).thenAnswer(i -> new SimpleTransactionStatus());
        doAnswer(i -> {
                    commits.incrementAndGet();
                    return null;
                })
                .when(manager)
                .commit(any());
        UUID sid = UUID.randomUUID(), vehicle = UUID.randomUUID(), driver = UUID.randomUUID();
        UUID route = UUID.randomUUID(), trip = UUID.randomUUID();
        var shipment =
                Shipment.builder().id(sid).status("PLANNED").customerId("QA").build();
        var order = new DispatchOrder();
        order.setId(UUID.randomUUID());
        order.setShipmentId(sid);
        order.setVehicleId(vehicle);
        order.setDriverId(driver);
        order.setDispatchCode("QA-DISPATCH");
        var saved = new AtomicBoolean();
        var saga = new AtomicReference<SagaStateLog>();
        when(shipments.findForDispatch(sid)).thenReturn(Optional.of(shipment));
        when(orders.findByDispatchCode("QA-DISPATCH"))
                .thenAnswer(i -> saved.get() ? Optional.of(order) : Optional.empty());
        when(orders.save(any())).thenAnswer(i -> {
            saved.set(true);
            return i.getArgument(0);
        });
        when(mapper.toEntity(any())).thenReturn(order);
        when(sagas.save(any())).thenAnswer(i -> {
            SagaStateLog value = i.getArgument(0);
            if (value.getId() == null) value.setId(UUID.randomUUID());
            saga.set(value);
            return value;
        });
        when(sagas.findById(any())).thenAnswer(i -> Optional.ofNullable(saga.get()));
        when(sagas.findFirstByShipmentIdOrderByCreatedAtDesc(sid)).thenAnswer(i -> Optional.ofNullable(saga.get()));
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            exchange.getRequestBody().readAllBytes();
            boolean tracking = exchange.getRequestURI().getPath().endsWith("/trips");
            int attempt = tracking ? calls.incrementAndGet() : 0;
            if (attempt == 1) firstTrackingCommit.set(commits.get());
            byte[] bytes =
                    ("{\"result\":{\"id\":\"" + (tracking ? trip : route) + "\"}}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            // Represent a committed remote trip whose response was lost; recovery must reuse its key.
            exchange.sendResponseHeaders(attempt == 1 ? 503 : 200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        try {
            var jdbc = mock(JdbcTemplate.class);
            when(jdbc.queryForList(anyString(), any(Object[].class)))
                    .thenReturn(List.of(Map.of(
                            "shipment_id",
                            sid.toString(),
                            "vehicle_id",
                            vehicle.toString(),
                            "driver_id",
                            driver.toString(),
                            "active_route_version_id",
                            route.toString(),
                            "status",
                            "SCHEDULED")));
            var flow = new TripDispatchSagaOrchestrator(
                    new TripDispatchSagaOrchestratorRepositoryCustomImpl(jdbc),
                    new InternalRestClientFactory("fixture-secret"),
                    shipments,
                    orders,
                    sagas,
                    outbox,
                    reservation,
                    mapper,
                    new ObjectMapper(),
                    manager);
            String url = "http://127.0.0.1:" + server.getAddress().getPort();
            ReflectionTestUtils.setField(flow, "routingServiceUrl", url);
            ReflectionTestUtils.setField(flow, "trackingServiceUrl", url);
            var request = DispatchOrderRequest.builder()
                    .dispatchCode("QA-DISPATCH")
                    .shipmentId(sid)
                    .vehicleId(vehicle)
                    .driverId(driver)
                    .assignedRouteVersionId(route)
                    .build();
            var failure = assertThrows(AppException.class, () -> flow.executeDispatchSaga(request));
            assertTrue(
                    firstTrackingCommit.get() >= 2,
                    "Reservation and route state must commit before Tracking is called: " + failure.getMessage());
            assertEquals("PROCESSING", order.getStatus());
            assertEquals("RECOVERY_REQUIRED", saga.get().getSagaStatus());
            verifyNoInteractions(outbox);
            flow.executeDispatchSaga(request);
            verify(reservation, times(1)).reserve(shipment, vehicle, driver);
            verify(outbox, times(1)).save(any());
            assertEquals(2, calls.get());
            assertEquals(trip, order.getTripId());
            assertEquals("ASSIGNED", order.getStatus());
            assertEquals("SUCCEEDED", saga.get().getSagaStatus());
        } finally {
            server.stop(0);
        }
    }
}
