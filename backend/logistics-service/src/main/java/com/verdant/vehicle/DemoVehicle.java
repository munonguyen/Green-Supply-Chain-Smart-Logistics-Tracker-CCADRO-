package com.verdant.vehicle;

import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.demo-enabled", havingValue = "true")
@RequiredArgsConstructor
public class DemoVehicle implements ApplicationRunner {
  private final VehicleRepository vehicles;

  public void run(ApplicationArguments args) {
    if (vehicles.count() == 0) {
      var v = new Vehicle();
      v.setPlateNumber("51C-DEMO");
      v.setMaxPayloadTons(new BigDecimal("12.00"));
      vehicles.save(v);
    }
  }
}
