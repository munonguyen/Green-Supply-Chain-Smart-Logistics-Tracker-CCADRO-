package com.verdant.shipment;

import com.verdant.shared.PageResponse;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/shipments")
@RequiredArgsConstructor
public class ShipmentController {
  private final ShipmentService service;

  @GetMapping
  public PageResponse<ShipmentDtos.View> list(
      Authentication auth,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "10") int size,
      @RequestParam(required = false) ShipmentStatus status) {
    return service.list(auth, page, size, status);
  }

  @GetMapping("/drivers")
  @PreAuthorize("hasRole('OPERATOR')")
  public List<ShipmentDtos.DriverView> drivers() {
    return service.drivers();
  }

  @GetMapping("/{id}")
  public ShipmentDtos.View get(@PathVariable Long id, Authentication auth) {
    return service.get(id, auth);
  }

  @PostMapping
  @PreAuthorize("hasRole('CUSTOMER')")
  @ResponseStatus(HttpStatus.CREATED)
  public ShipmentDtos.View create(
      @Valid @RequestBody ShipmentDtos.Create data, Authentication auth) {
    return service.create(data, auth);
  }

  @PostMapping("/{id}/assign")
  @PreAuthorize("hasRole('OPERATOR')")
  public ShipmentDtos.View assign(
      @PathVariable Long id, @Valid @RequestBody ShipmentDtos.Assign data) {
    return service.assign(id, data);
  }

  @PostMapping("/{id}/start")
  @PreAuthorize("hasRole('DRIVER')")
  public ShipmentDtos.View start(@PathVariable Long id, Authentication auth) {
    return service.start(id, auth);
  }

  @PostMapping("/{id}/deliver")
  @PreAuthorize("hasRole('DRIVER')")
  public ShipmentDtos.View deliver(
      @PathVariable Long id, @Valid @RequestBody ShipmentDtos.Deliver data, Authentication auth) {
    return service.deliver(id, data, auth);
  }

  @PostMapping("/{id}/complete")
  @PreAuthorize("hasRole('DRIVER')")
  public ShipmentDtos.View complete(
      @PathVariable Long id, @Valid @RequestBody ShipmentDtos.Complete data, Authentication auth) {
    return service.complete(id, data, auth);
  }

  @PostMapping("/{id}/cancel")
  @PreAuthorize("hasAnyRole('OPERATOR','CUSTOMER')")
  public ShipmentDtos.View cancel(@PathVariable Long id, Authentication auth) {
    return service.cancel(id, auth);
  }
}
