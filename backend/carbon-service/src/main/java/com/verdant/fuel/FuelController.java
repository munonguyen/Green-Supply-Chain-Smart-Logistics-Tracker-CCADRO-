package com.verdant.fuel;

import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class FuelController {
  private final FuelService service;

  @GetMapping("/shipments/{id}/carbon")
  public FuelService.Summary summary(@PathVariable Long id, Authentication auth) {
    return service.summary(id, auth);
  }

  @GetMapping("/shipments/{id}/fuel")
  @PreAuthorize("hasAnyRole('OPERATOR','DRIVER')")
  public List<FuelService.View> history(@PathVariable Long id, Authentication auth) {
    return service.history(id, auth);
  }

  @PostMapping("/shipments/{id}/fuel")
  @PreAuthorize("hasRole('DRIVER')")
  @ResponseStatus(HttpStatus.CREATED)
  public FuelService.View submit(
      @PathVariable Long id, @Valid @RequestBody FuelService.Submit data, Authentication auth) {
    return service.submit(id, data, auth);
  }

  @PostMapping("/fuel/{id}/review")
  @PreAuthorize("hasRole('OPERATOR')")
  public FuelService.View review(
      @PathVariable Long id, @Valid @RequestBody FuelService.Review data, Authentication auth) {
    return service.review(id, data, auth);
  }

  @GetMapping("/reports/co2")
  @PreAuthorize("hasRole('OPERATOR')")
  public List<FuelService.ReportRow> report() {
    return service.report();
  }
}
