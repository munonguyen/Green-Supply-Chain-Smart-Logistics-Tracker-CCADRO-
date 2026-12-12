package com.verdant.shipment;

import com.verdant.shared.*;
import com.verdant.shared.PageResponse;
import com.verdant.vehicle.VehicleRepository;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ShipmentService {
  private final ShipmentRepository shipments;
  private final VehicleRepository vehicles;
  private final AccountDirectory accounts;

  public PageResponse<ShipmentDtos.View> list(
      Authentication auth, int page, int size, ShipmentStatus status) {
    var user = Actor.from(auth);
    var request =
        PageRequest.of(
            Math.max(0, page), Math.max(1, Math.min(size, 50)), Sort.by("id").descending());
    return PageResponse.of(
        shipments
            .findVisible(
                user.role() == Role.CUSTOMER ? user.id() : null,
                user.role() == Role.DRIVER ? user.id() : null,
                status,
                request)
            .map(this::view));
  }

  public ShipmentDtos.View get(Long id, Authentication auth) {
    return view(visible(id, Actor.from(auth), false));
  }

  public List<ShipmentDtos.DriverView> drivers() {
    return accounts.drivers().stream()
        .map(
            a ->
                new ShipmentDtos.DriverView(
                    a.id(),
                    a.displayName(),
                    !shipments.existsByDriverIdAndStatusIn(a.id(), ShipmentStatus.OPEN)))
        .toList();
  }

  @Transactional
  public ShipmentDtos.View create(ShipmentDtos.Create data, Authentication auth) {
    var s = new Shipment();
    var customer = Actor.from(auth);
    s.setCustomerId(customer.id());
    s.setCustomerName(customer.displayName());
    s.setOrigin(data.origin().strip());
    s.setDestination(data.destination().strip());
    s.setCargoWeightTons(data.cargoWeightTons());
    return view(shipments.save(s));
  }

  @Transactional
  public ShipmentDtos.View assign(Long id, ShipmentDtos.Assign data) {
    var s = load(id, true);
    state(s, ShipmentStatus.NEW);
    var vehicle =
        vehicles
            .lockById(data.vehicleId())
            .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Không tìm thấy xe"));
    var driver = accounts.get(data.driverId());
    if (!vehicle.isActive()
        || shipments.existsByVehicleIdAndStatusIn(vehicle.getId(), ShipmentStatus.OPEN))
      throw error(HttpStatus.CONFLICT, "Xe không khả dụng");
    if (driver.role() != Role.DRIVER
        || shipments.existsByDriverIdAndStatusIn(driver.id(), ShipmentStatus.OPEN))
      throw error(HttpStatus.CONFLICT, "Tài xế không khả dụng");
    if (s.getCargoWeightTons().compareTo(vehicle.getMaxPayloadTons()) > 0)
      throw error(HttpStatus.UNPROCESSABLE_ENTITY, "Tải hàng vượt sức chở của xe");
    s.setVehicle(vehicle);
    s.setDriverId(driver.id());
    s.setDriverName(driver.displayName());
    s.setStatus(ShipmentStatus.ASSIGNED);
    shipments.saveAndFlush(s);
    return view(s);
  }

  @Transactional
  public ShipmentDtos.View start(Long id, Authentication auth) {
    var s = visible(id, Actor.from(auth), true);
    state(s, ShipmentStatus.ASSIGNED);
    s.setStatus(ShipmentStatus.IN_TRANSIT);
    s.setStartedAt(Instant.now());
    return view(s);
  }

  @Transactional
  public ShipmentDtos.View deliver(Long id, ShipmentDtos.Deliver data, Authentication auth) {
    var s = visible(id, Actor.from(auth), true);
    state(s, ShipmentStatus.IN_TRANSIT);
    s.setRecipientName(data.recipientName().strip());
    s.setDeliveredAt(Instant.now());
    s.setStatus(ShipmentStatus.DELIVERED);
    return view(s);
  }

  @Transactional
  public ShipmentDtos.View complete(Long id, ShipmentDtos.Complete data, Authentication auth) {
    var s = visible(id, Actor.from(auth), true);
    state(s, ShipmentStatus.DELIVERED);
    if (data.emptyDistanceKm().compareTo(data.totalDistanceKm()) > 0)
      throw error(HttpStatus.UNPROCESSABLE_ENTITY, "Km rỗng không được lớn hơn tổng km");
    s.setTotalDistanceKm(data.totalDistanceKm());
    s.setEmptyDistanceKm(data.emptyDistanceKm());
    s.setCompletedAt(Instant.now());
    s.setStatus(ShipmentStatus.COMPLETED);
    return view(s);
  }

  @Transactional
  public ShipmentDtos.View cancel(Long id, Authentication auth) {
    var user = Actor.from(auth);
    var s = visible(id, user, true);
    if (s.getStatus() != ShipmentStatus.NEW
        && (s.getStatus() != ShipmentStatus.ASSIGNED || user.role() != Role.OPERATOR))
      throw error(HttpStatus.CONFLICT, "Chỉ hủy đơn mới hoặc đơn được điều phối nhưng chưa chạy");
    s.setStatus(ShipmentStatus.CANCELLED);
    return view(s);
  }

  public Shipment visible(Long id, Actor user, boolean lock) {
    var s = load(id, lock);
    if (user.role() == Role.CUSTOMER && !s.getCustomerId().equals(user.id())
        || user.role() == Role.DRIVER
            && (s.getDriverId() == null || !s.getDriverId().equals(user.id())))
      throw error(HttpStatus.FORBIDDEN, "Không có quyền xem hoặc thao tác đơn này");
    return s;
  }

  private Shipment load(Long id, boolean lock) {
    return (lock ? shipments.lockById(id) : shipments.findById(id))
        .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Không tìm thấy đơn"));
  }

  private void state(Shipment shipment, ShipmentStatus expected) {
    if (shipment.getStatus() != expected)
      throw error(HttpStatus.CONFLICT, "Trạng thái đã thay đổi; tải lại trước khi tiếp tục");
  }

  private ShipmentDtos.View view(Shipment s) {
    return new ShipmentDtos.View(
        s.getId(),
        s.getOrigin(),
        s.getDestination(),
        s.getCargoWeightTons(),
        s.getStatus(),
        s.getCustomerName(),
        s.getDriverId(),
        s.getDriverName(),
        s.getVehicle() == null ? null : s.getVehicle().getId(),
        s.getVehicle() == null ? null : s.getVehicle().getPlateNumber(),
        s.getCreatedAt(),
        s.getStartedAt(),
        s.getDeliveredAt(),
        s.getCompletedAt(),
        s.getRecipientName(),
        s.getTotalDistanceKm(),
        s.getEmptyDistanceKm());
  }

  public Contracts.Shipment context(Long id) {
    var s = load(id, false);
    return new Contracts.Shipment(
        s.getId(),
        s.getCustomerId(),
        s.getCustomerName(),
        s.getDriverId(),
        s.getDriverName(),
        s.getOrigin(),
        s.getDestination(),
        s.getVehicle() == null ? null : s.getVehicle().getPlateNumber(),
        s.getStatus().name(),
        s.getTotalDistanceKm(),
        s.getEmptyDistanceKm(),
        s.getCompletedAt());
  }

  private ResponseStatusException error(HttpStatus status, String message) {
    return new ResponseStatusException(status, message);
  }
}
