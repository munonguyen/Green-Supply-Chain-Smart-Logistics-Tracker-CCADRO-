package com.ccadro.hubshipper.service;

import com.ccadro.hubshipper.dto.HubAuthContext;
import com.ccadro.hubshipper.dto.request.UpdateShipperProfileRequest;
import com.ccadro.hubshipper.dto.request.VerifyShipperKycRequest;
import com.ccadro.hubshipper.entity.HubLocalShipper;
import com.ccadro.hubshipper.repository.HubLocalShipperRepository;
import com.ccadro.hubshipper.validate.HubIsolationValidator;
import java.time.Instant;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Manages hub shipper personal profile updates and KYC verification status changes. */
@Service
@RequiredArgsConstructor
public class HubShipperProfileService {

  private final HubLocalShipperRepository shipperRepository;
  private final HubIsolationValidator hubIsolationValidator;
  private final HubShipperRealtimeBroadcaster realtimeBroadcaster;

  @Transactional
  public HubLocalShipper updateShipperProfile(
      String shipperCode, UpdateShipperProfileRequest request, HubAuthContext authContext) {
    HubLocalShipper shipper =
        shipperRepository
            .findByShipperCode(shipperCode.trim())
            .orElseThrow(
                () -> new IllegalArgumentException("Không tìm thấy Shipper: " + shipperCode));
    hubIsolationValidator.validateShipperProfileEditAccess(authContext, shipper);

    if (hasText(request.getFullName())) shipper.setFullName(request.getFullName().trim());
    if (request.getAvatarUrl() != null) {
      shipper.setAvatarUrl(request.getAvatarUrl().isBlank() ? null : request.getAvatarUrl().trim());
    }
    if (hasText(request.getPhone())) shipper.setPhone(request.getPhone().trim());
    if (hasText(request.getPermanentAddress())) {
      shipper.setPermanentAddress(request.getPermanentAddress().trim());
    }
    if (hasText(request.getEmergencyContactName())) {
      shipper.setEmergencyContactName(request.getEmergencyContactName().trim());
    }
    if (hasText(request.getEmergencyContactPhone())) {
      shipper.setEmergencyContactPhone(request.getEmergencyContactPhone().trim());
    }
    if (hasText(request.getCccdMasked())) shipper.setCccdMasked(request.getCccdMasked().trim());
    if (hasText(request.getCccdIssuedBy())) {
      shipper.setCccdIssuedBy(request.getCccdIssuedBy().trim());
    }
    if (hasText(request.getCccdIssuedDate())) {
      shipper.setCccdIssuedDate(request.getCccdIssuedDate().trim());
    }
    if (hasText(request.getCriminalRecordCode())) {
      shipper.setCriminalRecordCode(request.getCriminalRecordCode().trim());
    }
    if (hasText(request.getDriverLicenseClass())) {
      shipper.setDriverLicenseClass(
          request.getDriverLicenseClass().trim().toUpperCase(Locale.ROOT));
    }
    if (hasText(request.getDriverLicenseMasked())) {
      shipper.setDriverLicenseMasked(request.getDriverLicenseMasked().trim());
    }
    if (hasText(request.getDriverLicenseExpiryDate())) {
      shipper.setDriverLicenseExpiryDate(request.getDriverLicenseExpiryDate().trim());
    }
    if (request.getColdChainCertified() != null) {
      shipper.setColdChainCertified(request.getColdChainCertified());
    }
    if (hasText(request.getVehiclePlate())) {
      shipper.setVehiclePlate(request.getVehiclePlate().trim().toUpperCase(Locale.ROOT));
    }
    if (hasText(request.getVehicleType())) shipper.setVehicleType(request.getVehicleType().trim());
    if (hasText(request.getVehicleRegistrationNo())) {
      shipper.setVehicleRegistrationNo(request.getVehicleRegistrationNo().trim());
    }
    if (hasText(request.getGpsDeviceCode())) {
      shipper.setGpsDeviceCode(request.getGpsDeviceCode().trim().toUpperCase(Locale.ROOT));
    }
    if (hasText(request.getInspectionExpiryDate())) {
      shipper.setInspectionExpiryDate(request.getInspectionExpiryDate().trim());
    }
    if (hasText(request.getInsuranceExpiryDate())) {
      shipper.setInsuranceExpiryDate(request.getInsuranceExpiryDate().trim());
    }
    if (hasText(request.getHealthCheckExpiryDate())) {
      shipper.setHealthCheckExpiryDate(request.getHealthCheckExpiryDate().trim());
    }
    if (hasText(request.getShiftStatus())) {
      shipper.setShiftStatus(request.getShiftStatus().trim().toUpperCase(Locale.ROOT));
    }
    shipper.setUpdatedAt(Instant.now());
    HubLocalShipper saved = shipperRepository.save(shipper);
    emitRealtime(
        saved.getHubCode(),
        saved.getShipperCode(),
        "SHIPPER_PROFILE_UPDATED",
        saved.getShipperCode());
    return saved;
  }

  @Transactional
  public HubLocalShipper verifyShipperKyc(
      String shipperCode, VerifyShipperKycRequest request, HubAuthContext authContext) {
    HubLocalShipper shipper =
        shipperRepository
            .findByShipperCode(shipperCode.trim())
            .orElseThrow(
                () -> new IllegalArgumentException("Không tìm thấy Shipper: " + shipperCode));
    hubIsolationValidator.validateShipperVerificationAccess(authContext, shipper);

    Instant now = Instant.now();
    String nextStatus = request.getKycStatus().trim().toUpperCase(Locale.ROOT);
    shipper.setKycStatus(nextStatus);
    shipper.setKycNote(hasText(request.getKycNote()) ? request.getKycNote().trim() : null);
    shipper.setKycVerifiedAt("VERIFIED".equals(nextStatus) ? now : null);
    shipper.setKycVerifiedBy(authContext.username());
    shipper.setUpdatedAt(now);
    HubLocalShipper saved = shipperRepository.save(shipper);
    emitRealtime(
        saved.getHubCode(), saved.getShipperCode(), "SHIPPER_KYC_VERIFIED", saved.getShipperCode());
    return saved;
  }

  private void emitRealtime(String hubCode, String shipperCode, String eventType, String refCode) {
    if (realtimeBroadcaster != null) {
      realtimeBroadcaster.broadcastMutation(hubCode, shipperCode, eventType, refCode);
    }
  }

  private static boolean hasText(String value) {
    return value != null && !value.isBlank();
  }
}
