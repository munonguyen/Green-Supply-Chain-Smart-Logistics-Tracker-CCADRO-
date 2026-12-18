package com.ccadro.tracking.service;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.tracking.entity.Trip;
import com.ccadro.tracking.exception.AppException;
import com.ccadro.tracking.exception.ErrorCode;
import com.ccadro.tracking.repository.custom.DriverTripAccessRepositoryCustom;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class DriverTripAccess {
    private final DriverTripAccessRepositoryCustom queries;

    private final TrackingService tracking;

    public boolean isDriver(String scope) {
        return scope != null && Arrays.asList(scope.trim().split("\\s+")).contains("ROLE_DRIVER");
    }

    public UUID resolve(String username) {
        if (username == null || username.isBlank()) throw new AppException(ErrorCode.UNAUTHENTICATED);
        List<UUID> drivers = queries.findDriver(username);
        if (drivers.size() != 1)
            throw new AppException(ErrorCode.DRIVER_NOT_FOUND, "Tài khoản chưa liên kết duy nhất với hồ sơ tài xế");
        return drivers.get(0);
    }

    public void requireOwner(UUID tripId, String username) {
        if (!Boolean.TRUE.equals(queries.existsTrip(tripId, resolve(username)))) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }
    }

    @Transactional
    public Trip start(UUID tripId, String username, String scope) {
        if (!isDriver(scope)) throw new AppException(ErrorCode.UNAUTHORIZED);
        UUID driverId = resolve(username);
        var states = queries.lockTrip(tripId, driverId);
        if (states.isEmpty()) throw new AppException(ErrorCode.UNAUTHORIZED);
        Trip trip = tracking.getTripById(tripId);
        if ("EN_ROUTE".equals(states.get(0))) return trip;
        if (!"SCHEDULED".equals(states.get(0))
                || !Boolean.TRUE.equals(
                        queries.existsDispatchOrder(tripId, trip.getShipmentId(), trip.getVehicleId(), driverId))) {
            throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, "Chuyến chưa có lệnh phân công hiệu lực");
        }
        if (!Boolean.TRUE.equals(queries.existsDriverDispatchQualification(driverId))) {
            throw new AppException(ErrorCode.DRIVER_LICENSE_INVALID, "Hồ sơ tài xế không còn đủ điều kiện xuất bến");
        }
        if (!Boolean.TRUE.equals(queries.findPreTripInspection(trip.getShipmentId(), trip.getVehicleId(), driverId))) {
            throw new AppException(
                    ErrorCode.PRE_TRIP_INSPECTION_FAILED,
                    "Cần biên bản Pre-trip đạt trong 24 giờ của đúng vận đơn, xe và tài xế");
        }
        if (Boolean.TRUE.equals(queries.existsContainer(trip.getShipmentId(), trip.getVehicleId(), driverId))) {
            throw new AppException(
                    ErrorCode.INVALID_REQUEST_ARGUMENT, "Cần Dispatcher xác nhận bước xuất bến của container");
        }
        // Serialize departure with container inspection writes (same container row lock).
        queries.lockContainer(trip.getShipmentId());
        if (Boolean.TRUE.equals(queries.existsContainerForStart(trip.getShipmentId()))) {
            throw new AppException(
                    ErrorCode.PRE_TRIP_INSPECTION_FAILED,
                    "Container chưa có hồ sơ kiểm tra an toàn đạt trong 24 giờ của đúng loại; cần điều phối rà soát lại");
        }
        if (queries.updateVehicle(trip.getVehicleId()) != 1 || queries.updateDriver(driverId) != 1) {
            throw new AppException(ErrorCode.DRIVER_NOT_AVAILABLE, "Xe hoặc tài xế không còn được giữ chỗ");
        }
        queries.updateContainer(trip.getShipmentId(), trip.getVehicleId(), driverId);
        return tracking.startTrip(tripId);
    }
}
