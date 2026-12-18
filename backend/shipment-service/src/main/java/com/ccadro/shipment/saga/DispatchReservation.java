package com.ccadro.shipment.saga;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.ccadro.shipment.entity.Shipment;
import com.ccadro.shipment.exception.AppException;
import com.ccadro.shipment.exception.ErrorCode;
import com.ccadro.shipment.repository.custom.DispatchReservationRepositoryCustom;

import lombok.RequiredArgsConstructor;

/** Holds the vehicle and driver rows in the same short MySQL transaction as the dispatch order. */
@Component
@RequiredArgsConstructor
public class DispatchReservation {
    private final DispatchReservationRepositoryCustom queries;

    UUID reserve(Shipment shipment, UUID vehicleId, UUID driverId) {
        UUID shipmentId = shipment.getId();
        UUID containerId = queries.findShipment(shipmentId);
        var pinned = queries.lockContainer(shipmentId, containerId, vehicleId, driverId);
        if (pinned.size() > 1
                || pinned.stream().anyMatch(entry -> !entry.matches())
                || (containerId != null && pinned.stream().anyMatch(entry -> !containerId.equals(entry.id())))) {
            throw new AppException(
                    ErrorCode.INVALID_REQUEST_ARGUMENT, "Xe và tài xế phải khớp phân công trên container");
        }
        if (containerId != null && pinned.isEmpty()) {
            throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, "Cần phân công container trước khi tạo lệnh");
        }

        var vehicles = queries.lockVehicle(vehicleId);
        if (vehicles.isEmpty()) throw new AppException(ErrorCode.VEHICLE_NOT_FOUND);
        var vehicle = vehicles.get(0);
        String expected = pinned.isEmpty() ? "AVAILABLE" : "ASSIGNED";
        if (!expected.equals(vehicle.status())) throw new AppException(ErrorCode.VEHICLE_MAINTENANCE_REQUIRED);
        if (vehicle.payload() == null
                || shipment.getCargoWeightTons() == null
                || shipment.getCargoWeightTons().compareTo(vehicle.payload()) > 0) {
            throw new AppException(ErrorCode.INVALID_CARGO_WEIGHT, "Thiếu tải trọng hoặc hàng vượt tải trọng xe");
        }

        var drivers = queries.lockDriver(driverId);
        if (drivers.isEmpty()) throw new AppException(ErrorCode.DRIVER_NOT_FOUND);
        if (!expected.equals(drivers.get(0))) throw new AppException(ErrorCode.DRIVER_NOT_AVAILABLE);
        var issues = queries.findDriverDispatchQualification(driverId);
        if (issues.size() != 1 || issues.get(0) != null) {
            throw new AppException(
                    ErrorCode.DRIVER_LICENSE_INVALID,
                    issues.size() == 1 ? issues.get(0) : "Không xác minh được hồ sơ tài xế");
        }
        if (pinned.isEmpty()) {
            queries.updateVehicle(vehicleId);
            queries.updateDriver(driverId);
        }
        return pinned.isEmpty() ? null : pinned.get(0).id();
    }
}
