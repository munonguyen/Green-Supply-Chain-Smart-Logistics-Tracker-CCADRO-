package com.ccadro.carbon.service;

import com.ccadro.carbon.dto.request.PodSubmissionRequest;
import com.ccadro.carbon.dto.response.PodResponse;
import com.ccadro.carbon.mapper.PodMapper;
import com.ccadro.carbon.repository.ProofOfDeliveryRepository;
import com.ccadro.carbon.validate.CarbonComplianceValidator;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Delivery evidence only. No carbon side effect or implicit trip closure. */
@Service
@RequiredArgsConstructor
public class PodService {
  private final ProofOfDeliveryRepository proofOfDeliveryRepository;
  private final PodMapper podMapper;
  private final CarbonComplianceValidator carbonComplianceValidator;
  private final JdbcTemplate jdbc;

  @Transactional
  public PodResponse submitDelivery(PodSubmissionRequest request, String actor, String scope) {
    var roles = scope == null ? List.<String>of() : Arrays.asList(scope.split("\\s+"));
    boolean operations =
        roles.stream()
            .anyMatch(r -> Set.of("ROLE_ADMIN", "ROLE_OPERATOR", "ROLE_DISPATCHER").contains(r));
    if (actor == null || actor.isBlank() || (!operations && !roles.contains("ROLE_DRIVER")))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Delivery role required");
    var rows =
        jdbc.queryForList(
            "SELECT shipment_id,driver_id,status FROM trip WHERE id=? AND NOT is_deleted FOR"
                + " UPDATE",
            request.getTripId());
    if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Trip not found");
    var trip = rows.get(0);
    if (!Objects.equals(
        Objects.toString(trip.get("shipment_id"), ""),
        Objects.toString(request.getShipmentId(), "")))
      throw new ResponseStatusException(
          HttpStatus.UNPROCESSABLE_ENTITY, "Shipment does not belong to trip");
    if (!operations) {
      Integer own =
          jdbc.queryForObject(
              "SELECT COUNT(*) FROM driver WHERE id=? AND account_username=? AND NOT is_deleted",
              Integer.class,
              trip.get("driver_id"),
              actor);
      if (own == null || own != 1)
        throw new ResponseStatusException(
            HttpStatus.FORBIDDEN, "Driver can only submit delivery for own trip");
    }
    if (!Set.of("EN_ROUTE", "DELAYED", "IN_TRANSIT", "COMPLETED").contains(trip.get("status")))
      throw new ResponseStatusException(
          HttpStatus.UNPROCESSABLE_ENTITY, "Trip must have started before delivery");
    carbonComplianceValidator.ensurePodNotYetSubmitted(request.getTripId());
    var pod = podMapper.toEntity(request);
    pod.setDeliveryTime(Instant.now());
    pod.setDistanceSource("DELIVERY_DECLARED");
    pod.setIsQualityApproved(false);
    carbonComplianceValidator.requirePositiveActualDistance(pod);
    return podMapper.toResponse(proofOfDeliveryRepository.save(pod));
  }
}
