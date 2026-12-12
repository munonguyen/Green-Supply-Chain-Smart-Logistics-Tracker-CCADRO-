package com.verdant.shipment;

import com.verdant.shared.Contracts;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/internal/shipments")
@RequiredArgsConstructor
public class InternalShipmentController {
  private final ShipmentService service;

  @GetMapping("/{id}")
  public Contracts.Shipment get(@PathVariable Long id) {
    return service.context(id);
  }
}
