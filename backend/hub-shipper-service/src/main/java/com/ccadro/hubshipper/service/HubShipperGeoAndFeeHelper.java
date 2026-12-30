package com.ccadro.hubshipper.service;

import com.ccadro.hubshipper.entity.ContainerCargoManifestItem;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Pure stateless helpers for hub shipper distance, shift payout calculation, and timeline JSON. */
final class HubShipperGeoAndFeeHelper {

  private static final double EARTH_RADIUS_KM = 6371.0;
  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
  private static final DateTimeFormatter HH_MM_FMT = DateTimeFormatter.ofPattern("HH:mm");

  static final long BASE_STOP_FEE_VND = 38_000L;
  static final long COLD_CHAIN_BONUS_VND = 22_000L;
  static final long WEIGHT_SURCHARGE_PER_100KG_VND = 12_000L;
  static final long DAILY_GEM_BONUS_VND = 120_000L;

  private HubShipperGeoAndFeeHelper() {}

  record ShiftFeeBreakdown(
      long baseFee, long coldBonus, long weightFee, long gemBonus, long totalEarned) {}

  static ShiftFeeBreakdown calculateShiftFees(
      List<ContainerCargoManifestItem> delivered, int totalAssignedCount) {
    long baseFee = 0L;
    long coldBonus = 0L;
    long weightFee = 0L;
    for (ContainerCargoManifestItem item : delivered) {
      baseFee += BASE_STOP_FEE_VND;
      if (Boolean.TRUE.equals(item.getRequiresColdChain())) {
        coldBonus += COLD_CHAIN_BONUS_VND;
      }
      double weightKg = item.getWeightKg() != null ? item.getWeightKg() : 50.0;
      weightFee += Math.round((weightKg / 100.0) * WEIGHT_SURCHARGE_PER_100KG_VND);
    }
    boolean questUnlocked = totalAssignedCount > 0 && delivered.size() >= totalAssignedCount;
    long gemBonus = questUnlocked ? DAILY_GEM_BONUS_VND : 0L;
    return new ShiftFeeBreakdown(
        baseFee, coldBonus, weightFee, gemBonus, baseFee + coldBonus + weightFee + gemBonus);
  }

  static String appendTimelineStep(
      ObjectMapper objectMapper, String existingJson, String status, String note) {
    List<Map<String, Object>> steps = new ArrayList<>();
    if (existingJson != null && !existingJson.isBlank()) {
      try {
        List<Map<String, Object>> parsed =
            objectMapper.readValue(existingJson, new TypeReference<List<Map<String, Object>>>() {});
        if (parsed != null) {
          steps.addAll(parsed);
        }
      } catch (Exception ignored) {
        // Ignore malformed legacy timeline strings.
      }
    }
    Map<String, Object> entry = new LinkedHashMap<>();
    entry.put("time", ZonedDateTime.now(VN_ZONE).format(HH_MM_FMT));
    entry.put("status", status);
    entry.put("note", note);
    steps.add(entry);
    try {
      return objectMapper.writeValueAsString(steps);
    } catch (Exception ex) {
      return existingJson;
    }
  }

  static double calculateHaversineKm(double lat1, double lng1, double lat2, double lng2) {
    double dLat = Math.toRadians(lat2 - lat1);
    double dLng = Math.toRadians(lng2 - lng1);
    double a =
        Math.sin(dLat / 2) * Math.sin(dLat / 2)
            + Math.cos(Math.toRadians(lat1))
                * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2)
                * Math.sin(dLng / 2);
    double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    return EARTH_RADIUS_KM * c;
  }
}
