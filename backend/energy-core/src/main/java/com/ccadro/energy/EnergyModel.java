package com.ccadro.energy;

import java.util.*;

/** Transparent ICE tank-to-wheel model. Empirical validation is separate from calculation. */
public final class EnergyModel {
  public static final String VERSION = "ROAD_LOAD_ICE_V1";
  private static final double GRAVITY = 9.80665;
  private static final double AIR_DENSITY =
      1.225; // reference sea-level atmosphere; provenance is returned

  private EnergyModel() {}

  public record Profile(
      String fuelType,
      double emptyMassKg,
      double maxGrossMassKg,
      double dragAreaM2,
      double rollingResistance,
      double engineEfficiency,
      double drivetrainEfficiency,
      double fuelEnergyMjPerLiter,
      double movingNoLoadLitersPerHour,
      double idleLitersPerHour,
      double coldStartExtraLiters,
      double auxiliaryLitersPerHour,
      double heightMeters,
      double widthMeters,
      double lengthMeters) {
    public Profile {
      if (fuelType == null || !Set.of("DIESEL", "GASOLINE").contains(fuelType))
        throw invalid("Chỉ hỗ trợ động cơ diesel/xăng; không quy đổi kWh hoặc kg thành lít");
      range(emptyMassKg, 500, 60000, "Khối lượng xe rỗng");
      range(maxGrossMassKg, emptyMassKg, 100000, "Tổng trọng lượng cho phép");
      range(dragAreaM2, 1, 25, "CdA");
      range(rollingResistance, .002, .04, "Cản lăn");
      range(engineEfficiency, .1, .6, "Hiệu suất động cơ");
      range(drivetrainEfficiency, .5, 1, "Hiệu suất truyền động");
      range(fuelEnergyMjPerLiter, 20, 45, "Nhiệt trị MJ/L");
      range(movingNoLoadLitersPerHour, 0, 15, "Tiêu hao không tải khi chạy");
      range(idleLitersPerHour, 0, 15, "Tiêu hao nổ máy chờ");
      range(coldStartExtraLiters, 0, 10, "Nhiên liệu khởi động lạnh");
      range(auxiliaryLitersPerHour, 0, 20, "Tiêu hao máy lạnh/phụ trợ");
      range(heightMeters, 1, 6, "Chiều cao");
      range(widthMeters, 1, 3, "Chiều rộng");
      range(lengthMeters, 2, 30, "Chiều dài");
    }
  }

  /** movingSeconds excludes idle/engine-off time. Signed grade is uniform per segment. */
  public record Segment(
      double distanceMeters,
      double movingSeconds,
      double idleEngineOnSeconds,
      double engineOffSeconds,
      Integer stopStartCount,
      Double gradePercent,
      Double headwindMetersPerSecond,
      boolean coldStart,
      boolean auxiliaryOn) {
    public Segment {
      range(distanceMeters, 0, 2000000, "Cự ly đoạn");
      range(movingSeconds, 0, 86400, "Thời gian chạy");
      range(idleEngineOnSeconds, 0, 86400, "Thời gian chờ nổ máy");
      range(engineOffSeconds, 0, 86400, "Thời gian tắt máy");
      if (distanceMeters > 0 && movingSeconds <= 0 || distanceMeters == 0 && movingSeconds > 0)
        throw invalid("Cự ly và thời gian chạy không khớp");
      if (distanceMeters > 0 && distanceMeters / movingSeconds * 3.6 > 160)
        throw invalid("Tốc độ đoạn vượt phạm vi mô hình xe tải");
      if (stopStartCount != null && (stopStartCount < 0 || stopStartCount > 10000))
        throw invalid("Số lần dừng/đề-pa không hợp lệ");
      if (gradePercent != null) range(gradePercent, -25, 25, "Độ dốc");
      if (headwindMetersPerSecond != null) range(headwindMetersPerSecond, -50, 50, "Gió dọc tuyến");
    }

    public double elapsedSeconds() {
      return movingSeconds + idleEngineOnSeconds + engineOffSeconds;
    }
  }

  public record Estimate(
      String modelVersion,
      double mainEngineLiters,
      double auxiliaryLiters,
      double totalLiters,
      double distanceKm,
      double elapsedSeconds,
      double idleSeconds,
      double tractionLiters,
      double noLoadMovingLiters,
      double idlingLiters,
      double coldStartLiters,
      double grossMassKg,
      List<String> assumptions) {}

  public static Estimate estimate(Profile p, double payloadKg, List<Segment> segments) {
    range(payloadKg, 0, p.maxGrossMassKg() - p.emptyMassKg(), "Khối lượng hàng");
    if (segments == null || segments.isEmpty() || segments.size() > 10000)
      throw invalid("Cần 1–10.000 đoạn hành trình");
    double mass = p.emptyMassKg() + payloadKg,
        traction = 0,
        moving = 0,
        idle = 0,
        cold = 0,
        aux = 0,
        meters = 0,
        elapsed = 0,
        idleSeconds = 0;
    int coldStarts = 0;
    Set<String> assumptions = new LinkedHashSet<>();
    for (Segment s : segments) {
      if (s == null) throw invalid("Đoạn hành trình không được rỗng");
      double speed = s.movingSeconds() > 0 ? s.distanceMeters() / s.movingSeconds() : 0;
      if (s.gradePercent() == null) assumptions.add("GRADE_UNKNOWN_ASSUMED_FLAT");
      if (s.headwindMetersPerSecond() == null) assumptions.add("WIND_UNKNOWN_ASSUMED_ZERO");
      if (s.stopStartCount() == null) assumptions.add("STOP_START_UNKNOWN_ASSUMED_ZERO");
      double grade = Math.atan((s.gradePercent() == null ? 0 : s.gradePercent()) / 100.0);
      double airSpeed =
          Math.max(
              0, speed + (s.headwindMetersPerSecond() == null ? 0 : s.headwindMetersPerSecond()));
      double rolling =
          mass * GRAVITY * p.rollingResistance() * Math.cos(grade) * s.distanceMeters();
      double aero = .5 * AIR_DENSITY * p.dragAreaM2() * airSpeed * airSpeed * s.distanceMeters();
      double slope = mass * GRAVITY * Math.sin(grade) * s.distanceMeters();
      double starts =
          .5 * mass * speed * speed * (s.stopStartCount() == null ? 0 : s.stopStartCount());
      // No invented regeneration credit for a combustion truck. Braking energy is not recovered.
      double wheelJoules = Math.max(0, rolling + aero + slope) + starts;
      traction +=
          wheelJoules
              / 1_000_000
              / (p.fuelEnergyMjPerLiter() * p.engineEfficiency() * p.drivetrainEfficiency());
      moving += p.movingNoLoadLitersPerHour() * s.movingSeconds() / 3600;
      idle += p.idleLitersPerHour() * s.idleEngineOnSeconds() / 3600;
      if (s.coldStart()) {
        coldStarts++;
        cold += p.coldStartExtraLiters();
      }
      if (s.auxiliaryOn()) aux += p.auxiliaryLitersPerHour() * s.elapsedSeconds() / 3600;
      meters += s.distanceMeters();
      elapsed += s.elapsedSeconds();
      idleSeconds += s.idleEngineOnSeconds();
    }
    if (coldStarts > 1) throw invalid("Chỉ tính một lần khởi động lạnh trên cùng một hành trình");
    assumptions.add("REFERENCE_AIR_DENSITY_1_225_KG_M3");
    assumptions.add("CONSTANT_EFFICIENCY_MODEL_REQUIRES_FIELD_CALIBRATION");
    double main = traction + moving + idle + cold;
    return new Estimate(
        VERSION,
        main,
        aux,
        main + aux,
        meters / 1000,
        elapsed,
        idleSeconds,
        traction,
        moving,
        idle,
        cold,
        mass,
        List.copyOf(assumptions));
  }

  public static double actualConsumed(
      String method, Double start, Double end, double refueled, double removed) {
    if (start == null || end == null) throw invalid("Cần chỉ số đầu và cuối để đo nhiên liệu");
    range(start, 0, 1e12, "Chỉ số đầu");
    range(end, 0, 1e12, "Chỉ số cuối");
    range(refueled, 0, 10000, "Nạp thêm");
    range(removed, 0, 10000, "Xuất/chuyển nhiên liệu");
    double liters;
    if ("CAN_CONSUMED_COUNTER".equals(method)) {
      if (refueled != 0 || removed != 0)
        throw invalid("Bộ đếm tiêu thụ CAN không cộng lượng đổ vào bồn");
      liters = end - start;
    } else if ("TANK_BALANCE".equals(method)) liters = start + refueled - end - removed;
    else
      throw invalid(
          "Hóa đơn mua nhiên liệu không phải phép đo tiêu thụ; cần bộ đếm CAN hoặc cân bằng bồn");
    if (liters < 0)
      throw invalid("Bộ đếm reset hoặc cân bằng bồn âm: cần tách và đối soát khoảng đo");
    return liters;
  }

  public static void range(double v, double min, double max, String field) {
    if (!Double.isFinite(v) || v < min || v > max)
      throw invalid(field + " phải hữu hạn trong khoảng " + min + "–" + max);
  }

  private static IllegalArgumentException invalid(String value) {
    return new IllegalArgumentException(value);
  }
}
