package com.ccadro.energy;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;

class EnergyModelTest {
  static EnergyModel.Profile truck() {
    return new EnergyModel.Profile(
        "DIESEL", 13000, 40000, 6, .007, .4, .9, 35.8, 2, 2, .2, 1, 4, 2.5, 16);
  }

  static EnergyModel.Segment segment(
      double km, double hours, double idle, int stops, double grade) {
    return new EnergyModel.Segment(
        km * 1000, hours * 3600, idle * 3600, 0, stops, grade, 0.0, false, false);
  }

  @Test
  void congestionIsFuelFromIdleAndRepeatedAccelerationNotAMagicPercent() {
    var free = EnergyModel.estimate(truck(), 15000, List.of(segment(40, .8, 0, 0, 0)));
    var jam = EnergyModel.estimate(truck(), 15000, List.of(segment(40, 1.1, .5, 25, 0)));
    assertTrue(jam.mainEngineLiters() > free.mainEngineLiters());
    assertEquals(1, jam.idlingLiters(), 1e-10);
  }

  @Test
  void fullTruckUphillAndHeadwindRequireMoreEnergy() {
    var flat = EnergyModel.estimate(truck(), 0, List.of(segment(10, .2, 0, 0, 0)));
    var loaded = EnergyModel.estimate(truck(), 20000, List.of(segment(10, .2, 0, 0, 0)));
    var hill = EnergyModel.estimate(truck(), 20000, List.of(segment(10, .2, 0, 0, 4)));
    var wind =
        EnergyModel.estimate(
            truck(),
            0,
            List.of(new EnergyModel.Segment(10000, 720, 0, 0, 0, 0.0, 10.0, false, false)));
    assertTrue(loaded.totalLiters() > flat.totalLiters());
    assertTrue(hill.totalLiters() > loaded.totalLiters());
    assertTrue(wind.totalLiters() > flat.totalLiters());
  }

  @Test
  void engineOffDoesNotBurnMainFuelButAReeferCanStillBurnFuel() {
    var result =
        EnergyModel.estimate(
            truck(),
            1000,
            List.of(new EnergyModel.Segment(0, 0, 0, 3600, 0, 0.0, 0.0, false, true)));
    assertEquals(0, result.mainEngineLiters());
    assertEquals(1, result.auxiliaryLiters());
  }

  @Test
  void downhillNeverCreatesNegativeConsumptionAndUnknownFeaturesRemainDisclosed() {
    assertTrue(
        EnergyModel.estimate(truck(), 1000, List.of(segment(5, .1, 0, 0, -20))).mainEngineLiters()
            >= 0);
    var estimate =
        EnergyModel.estimate(
            truck(),
            1000,
            List.of(new EnergyModel.Segment(1000, 200, 0, 0, null, null, null, false, false)));
    assertTrue(estimate.assumptions().contains("GRADE_UNKNOWN_ASSUMED_FLAT"));
    assertTrue(estimate.assumptions().contains("STOP_START_UNKNOWN_ASSUMED_ZERO"));
  }

  @Test
  void countersAndTankBalanceHaveDifferentMeaningsAndResetIsNotNegativeEmission() {
    assertEquals(12, EnergyModel.actualConsumed("CAN_CONSUMED_COUNTER", 100.0, 112.0, 0, 0));
    assertEquals(25, EnergyModel.actualConsumed("TANK_BALANCE", 100.0, 120.0, 50, 5));
    assertThrows(
        IllegalArgumentException.class,
        () -> EnergyModel.actualConsumed("CAN_CONSUMED_COUNTER", 200.0, 3.0, 0, 0));
    assertThrows(
        IllegalArgumentException.class,
        () -> EnergyModel.actualConsumed("FUEL_RECEIPT", 0.0, 100.0, 0, 0));
  }

  @Test
  void noNonfiniteValuesOrOverloadedTruckOrDoubleColdStarts() {
    assertThrows(
        IllegalArgumentException.class,
        () -> EnergyModel.estimate(truck(), 28000, List.of(segment(1, .1, 0, 0, 0))));
    assertThrows(
        IllegalArgumentException.class,
        () -> new EnergyModel.Segment(Double.NaN, 100, 0, 0, 0, 0.0, 0.0, false, false));
    var cold = new EnergyModel.Segment(1000, 200, 0, 0, 0, 0.0, 0.0, true, false);
    assertThrows(
        IllegalArgumentException.class,
        () -> EnergyModel.estimate(truck(), 1000, List.of(cold, cold)));
  }

  @Test
  void EPAFactorsAreUnitConversionsAndNotAnArbitraryTTWShare() {
    assertEquals(10.21 / 3.785411784, FuelFactors.ttwCo2KgPerLiter("DIESEL"), 1e-9);
  }

  @Test
  void holdoutCannotFitItselfToCreateNinetyNinePercentAccuracy() {
    var samples = new ArrayList<Calibration.Sample>();
    for (int i = 0; i < 100; i++)
      samples.add(
          new Calibration.Sample(
              "trip-" + i, Instant.EPOCH.plusSeconds(i), 10, i < 70 ? 20 : 100, 1000, .1));
    var report = Calibration.evaluate(samples, 30);
    assertEquals(2, report.correctionFactor());
    assertEquals(80, report.wapePct(), 1e-9);
    assertEquals("TARGET_NOT_MET", report.status());
    assertTrue(Collections.disjoint(report.trainingIds(), report.validationIds()));
  }

  @Test
  void insufficientSamplesCannotClaimAnAccuracyOrCorrection() {
    var r =
        Calibration.evaluate(
            List.of(new Calibration.Sample("a", Instant.EPOCH, 10, 20, 1000, .1)), 30);
    assertEquals("INSUFFICIENT_DATA", r.status());
    assertNull(r.wapePct());
    assertNull(r.correctionFactor());
  }

  @Test
  void exactSyntheticDataOnlyTestsMathNotAFieldAccuracyClaim() {
    var samples = new ArrayList<Calibration.Sample>();
    for (int i = 0; i < 100; i++)
      samples.add(
          new Calibration.Sample(
              "s" + i, Instant.EPOCH.plusSeconds(i), 10 + i, 2 * (10 + i), 5000, .2));
    var report = Calibration.evaluate(samples, 30);
    assertEquals(0, report.wapePct(), 1e-9);
    assertEquals("HOLDOUT_WITHIN_1_PERCENT", report.status());
    assertTrue(report.applicability().contains("Không chứng minh"));
  }

  @Test
  void simultaneousMeasurementsCannotPretendToBeAFutureHoldout() {
    var samples = new ArrayList<Calibration.Sample>();
    for (int i = 0; i < 100; i++)
      samples.add(new Calibration.Sample("s" + i, Instant.EPOCH, 10, 10, 5000, .1));
    assertEquals("INSUFFICIENT_DATA", Calibration.evaluate(samples, 30).status());
  }
}
