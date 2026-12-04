package com.ccadro.energy;

import java.time.Instant;
import java.util.*;

/**
 * Chronological holdout. The factor never fits the validation labels. No invented accuracy score.
 */
public final class Calibration {
  private Calibration() {}

  public record Sample(
      String id,
      Instant completedAt,
      double basePredictedLiters,
      double actualLiters,
      double payloadKg,
      double idleShare) {
    public Sample {
      if (id == null || completedAt == null)
        throw new IllegalArgumentException("Thiếu định danh/thời gian mẫu");
      EnergyModel.range(basePredictedLiters, .000001, 100000, "Dự báo gốc");
      EnergyModel.range(actualLiters, 0, 100000, "Tiêu thụ thực tế");
    }
  }

  public record Report(
      String status,
      int trainingTrips,
      int validationTrips,
      Double correctionFactor,
      Double wapePct,
      Double signedBiasPct,
      Double maeLiters,
      Double p95AbsolutePercentageError,
      Double within10Pct,
      Double minPayloadKg,
      Double maxPayloadKg,
      Double minIdleShare,
      Double maxIdleShare,
      List<String> trainingIds,
      List<String> validationIds,
      String applicability) {}

  public static Report evaluate(List<Sample> input, int minimumPerPartition) {
    if (minimumPerPartition < 10)
      throw new IllegalArgumentException("Cần ít nhất 10 mẫu trong mỗi phần train/holdout");
    var sorted =
        input.stream()
            .sorted(Comparator.comparing(Sample::completedAt).thenComparing(Sample::id))
            .toList();
    if (sorted.stream().map(Sample::id).distinct().count() != sorted.size())
      throw new IllegalArgumentException("Trùng mẫu/chuyến không được tăng cỡ mẫu kiểm chứng");
    int split = (int) Math.floor(sorted.size() * .7);
    while (split > 0
        && split < sorted.size()
        && sorted.get(split - 1).completedAt().equals(sorted.get(split).completedAt())) split--;
    if (split < minimumPerPartition || sorted.size() - split < minimumPerPartition)
      return new Report(
          "INSUFFICIENT_DATA",
          split,
          sorted.size() - split,
          null,
          null,
          null,
          null,
          null,
          null,
          null,
          null,
          null,
          null,
          List.of(),
          List.of(),
          "Chưa có đủ phép đo được duyệt để kiểm chứng mục tiêu 1–10% sai số.");
    var train = sorted.subList(0, split);
    var test = sorted.subList(split, sorted.size());
    double actualTrain = train.stream().mapToDouble(Sample::actualLiters).sum();
    if (actualTrain <= 0)
      throw new IllegalArgumentException("Không đủ tiêu thụ dương để hiệu chỉnh");
    double factor = actualTrain / train.stream().mapToDouble(Sample::basePredictedLiters).sum();
    EnergyModel.range(factor, .25, 4, "Hệ số hiệu chỉnh; ngoài khoảng phải xem lại hồ sơ xe");
    double actual = 0, error = 0, signed = 0;
    int within = 0;
    List<Double> ape = new ArrayList<>();
    for (Sample s : test) {
      double prediction = s.basePredictedLiters() * factor;
      double diff = prediction - s.actualLiters();
      actual += s.actualLiters();
      error += Math.abs(diff);
      signed += diff;
      if (s.actualLiters() > 0) {
        double a = Math.abs(diff) / s.actualLiters() * 100;
        ape.add(a);
        if (a <= 10) within++;
      } else if (prediction == 0) within++;
    }
    if (actual <= 0)
      throw new IllegalArgumentException("Tập holdout không có nhiên liệu tiêu thụ dương");
    ape.sort(Double::compare);
    double p95 =
        ape.isEmpty()
            ? Double.POSITIVE_INFINITY
            : ape.get(Math.max(0, (int) Math.ceil(ape.size() * .95) - 1));
    double wape = error / actual * 100, bias = signed / actual * 100;
    String status =
        ape.size() == test.size() && wape <= 1 && Math.abs(bias) <= .5 && p95 <= 2
            ? "HOLDOUT_WITHIN_1_PERCENT"
            : ape.size() == test.size() && wape <= 10 && Math.abs(bias) <= 5 && p95 <= 20
                ? "HOLDOUT_WITHIN_10_PERCENT"
                : "TARGET_NOT_MET";
    return new Report(
        status,
        train.size(),
        test.size(),
        factor,
        wape,
        bias,
        error / test.size(),
        p95,
        within * 100.0 / test.size(),
        test.stream().mapToDouble(Sample::payloadKg).min().orElse(0),
        test.stream().mapToDouble(Sample::payloadKg).max().orElse(0),
        test.stream().mapToDouble(Sample::idleShare).min().orElse(0),
        test.stream().mapToDouble(Sample::idleShare).max().orElse(0),
        train.stream().map(Sample::id).toList(),
        test.stream().map(Sample::id).toList(),
        "Sai số nhiên liệu trên holdout theo thời gian, trong miền tải/thời gian chờ đã quan sát."
            + " Không chứng minh độ chính xác CO₂, dữ liệu giao thông tương lai hay toàn bộ đội"
            + " xe.");
  }
}
