package com.ccadro.asset.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ccadro.asset.entity.Vehicle;
import com.ccadro.asset.entity.VehicleMaintenance;
import com.ccadro.asset.entity.enums.MaintenanceStatus;
import com.ccadro.asset.entity.enums.VehicleStatus;
import com.ccadro.asset.mapper.VehicleMaintenanceMapper;
import com.ccadro.asset.repository.VehicleMaintenanceRepository;
import com.ccadro.asset.repository.VehicleRepository;
import com.ccadro.asset.repository.custom.MaintenanceRepositoryCustomImpl;

class MaintenanceReleaseTest {
    @Test
    void completionRetainsOtherRepairAndThenRestoresTripState() {
        var vehicles = mock(VehicleRepository.class);
        var records = mock(VehicleMaintenanceRepository.class);
        var jdbc = mock(JdbcTemplate.class);
        var service = new MaintenanceService(
                new MaintenanceRepositoryCustomImpl(jdbc), vehicles, records, mock(VehicleMaintenanceMapper.class));
        UUID id = UUID.randomUUID(), vehicleId = UUID.randomUUID();
        var vehicle = new Vehicle();
        vehicle.setId(vehicleId);
        vehicle.setStatus(VehicleStatus.MAINTENANCE);
        var record = new VehicleMaintenance();
        record.setVehicleId(vehicleId);
        record.setStatus(MaintenanceStatus.IN_PROGRESS);
        when(jdbc.queryForList(anyString(), eq(String.class), eq(id))).thenReturn(List.of(vehicleId.toString()));
        when(vehicles.findForAssignment(vehicleId)).thenReturn(Optional.of(vehicle));
        when(records.findById(id)).thenReturn(Optional.of(record));
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(vehicleId))).thenReturn(1);
        service.completeMaintenance(id);
        assertEquals(VehicleStatus.MAINTENANCE, vehicle.getStatus());
        service.completeMaintenance(id);
        verify(records, times(1)).saveAndFlush(record);

        record.setStatus(MaintenanceStatus.IN_PROGRESS);
        when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(vehicleId))).thenReturn(0);
        when(jdbc.queryForList(contains("FROM trip"), eq(vehicleId)))
                .thenReturn(List.of(Map.of("status", "SCHEDULED")));
        service.completeMaintenance(id);
        assertEquals(VehicleStatus.ASSIGNED, vehicle.getStatus());
        record.setStatus(MaintenanceStatus.IN_PROGRESS);
        when(jdbc.queryForList(contains("FROM trip"), eq(vehicleId))).thenReturn(List.of(Map.of("status", "EN_ROUTE")));
        service.completeMaintenance(id);
        assertEquals(VehicleStatus.IN_TRANSIT, vehicle.getStatus());
        record.setStatus(MaintenanceStatus.IN_PROGRESS);
        when(jdbc.queryForList(contains("FROM trip"), eq(vehicleId))).thenReturn(List.of());
        service.completeMaintenance(id);
        assertEquals(VehicleStatus.AVAILABLE, vehicle.getStatus());
    }
}
