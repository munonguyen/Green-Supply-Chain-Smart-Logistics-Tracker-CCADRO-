package com.verdant.vehicle;

import com.verdant.shipment.ShipmentRepository;
import com.verdant.shipment.ShipmentStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/vehicles")
@PreAuthorize("hasRole('OPERATOR')")
@RequiredArgsConstructor
public class VehicleController {
  private final VehicleRepository vehicles;
  private final ShipmentRepository shipments;

  @GetMapping
  @Transactional(readOnly = true)
  public List<VehicleView> list() {
    return vehicles.findAllByOrderByPlateNumber().stream()
        .map(
            v ->
                new VehicleView(
                    v.getId(),
                    v.getPlateNumber(),
                    v.getMaxPayloadTons(),
                    v.isActive(),
                    v.isActive()
                        && !shipments.existsByVehicleIdAndStatusIn(v.getId(), ShipmentStatus.OPEN)))
        .toList();
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  public VehicleView create(@Valid @RequestBody SaveVehicle data) {
    var vehicle = new Vehicle();
    apply(vehicle, data);
    vehicles.save(vehicle);
    return new VehicleView(
        vehicle.getId(),
        vehicle.getPlateNumber(),
        vehicle.getMaxPayloadTons(),
        vehicle.isActive(),
        vehicle.isActive());
  }

  @PutMapping("/{id}")
  @Transactional
  public VehicleView update(@PathVariable Long id, @Valid @RequestBody SaveVehicle data) {
    var vehicle =
        vehicles
            .lockById(id)
            .orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy xe"));
    if (shipments.existsByVehicleIdAndStatusIn(id, ShipmentStatus.OPEN))
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Chỉ sửa xe khi không có chuyến đang mở");
    apply(vehicle, data);
    return new VehicleView(
        vehicle.getId(),
        vehicle.getPlateNumber(),
        vehicle.getMaxPayloadTons(),
        vehicle.isActive(),
        vehicle.isActive());
  }

  private void apply(Vehicle vehicle, SaveVehicle data) {
    vehicle.setPlateNumber(data.plateNumber().strip().toUpperCase(java.util.Locale.ROOT));
    vehicle.setMaxPayloadTons(data.maxPayloadTons());
    vehicle.setActive(data.active());
  }

  public record SaveVehicle(
      @NotBlank @Size(max = 20) String plateNumber,
      @NotNull @DecimalMin("0.01") @DecimalMax("100") @Digits(integer = 3, fraction = 2)
          BigDecimal maxPayloadTons,
      boolean active) {}

  public record VehicleView(
      Long id, String plateNumber, BigDecimal maxPayloadTons, boolean active, boolean available) {}
}
