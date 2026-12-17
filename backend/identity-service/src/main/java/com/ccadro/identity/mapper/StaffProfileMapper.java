package com.ccadro.identity.mapper;

import org.mapstruct.*;

import com.ccadro.identity.dto.request.StaffProfileRequest;
import com.ccadro.identity.dto.request.StaffVerificationRequest;
import com.ccadro.identity.dto.response.StaffProfileResponse;
import com.ccadro.identity.entity.StaffProfile;
import com.ccadro.identity.utils.MapperTextUtils;

/** Strict MapStruct mapper for StaffProfile CRUD and compliance verification with explicit allow-list mappings. */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR, imports = MapperTextUtils.class)
public interface StaffProfileMapper {

    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "employeeCode", expression = "java(MapperTextUtils.normalizeUpper(req.getEmployeeCode()))")
    @Mapping(target = "fullName", expression = "java(MapperTextUtils.trimOrNull(req.getFullName()))")
    @Mapping(target = "username", expression = "java(MapperTextUtils.trimLowerOrNull(req.getUsername()))")
    @Mapping(target = "email", expression = "java(MapperTextUtils.trimLowerOrNull(req.getEmail()))")
    @Mapping(target = "phone", expression = "java(MapperTextUtils.trimOrNull(req.getPhone()))")
    @Mapping(target = "roleCode", expression = "java(MapperTextUtils.normalizeUpper(req.getRoleCode()))")
    @Mapping(
            target = "staffCategory",
            expression = "java(MapperTextUtils.resolveStaffCategory(req.getRoleCode(), req.getStaffCategory()))")
    @Mapping(target = "department", expression = "java(MapperTextUtils.trimOrNull(req.getDepartment()))")
    @Mapping(target = "jobTitle", expression = "java(MapperTextUtils.trimOrNull(req.getJobTitle()))")
    @Mapping(
            target = "contractType",
            expression = "java(MapperTextUtils.normalizeOrDefault(req.getContractType(), \"FULL_TIME\"))")
    @Mapping(
            target = "shiftName",
            expression = "java(MapperTextUtils.normalizeOrDefault(req.getShiftName(), \"CA_HANH_CHINH\"))")
    @Mapping(
            target = "baseSalaryVnd",
            expression = "java(req.getBaseSalaryVnd() != null ? Math.max(0L, req.getBaseSalaryVnd()) : 15_000_000L)")
    @Mapping(
            target = "hireDate",
            expression = "java(req.getHireDate() != null ? req.getHireDate() : java.time.LocalDate.now())")
    @Mapping(target = "status", expression = "java(MapperTextUtils.normalizeOrDefault(req.getStatus(), \"ACTIVE\"))")
    @Mapping(target = "notes", expression = "java(MapperTextUtils.trimOrNull(req.getNotes()))")
    @Mapping(target = "nationalId", expression = "java(MapperTextUtils.trimOrNull(req.getNationalId()))")
    @Mapping(target = "dateOfBirth", source = "req.dateOfBirth")
    @Mapping(
            target = "verificationStatus",
            expression = "java(MapperTextUtils.normalizeOrDefault(req.getVerificationStatus(), \"PENDING_REVIEW\"))")
    @Mapping(target = "verificationNotes", expression = "java(MapperTextUtils.trimOrNull(req.getVerificationNotes()))")
    @Mapping(target = "backgroundCheckPassed", expression = "java(Boolean.TRUE.equals(req.getBackgroundCheckPassed()))")
    @Mapping(target = "licenseNumber", expression = "java(MapperTextUtils.normalizeUpper(req.getLicenseNumber()))")
    @Mapping(target = "licenseClass", expression = "java(MapperTextUtils.normalizeUpper(req.getLicenseClass()))")
    @Mapping(target = "licenseIssueDate", source = "req.licenseIssueDate")
    @Mapping(target = "licenseExpiryDate", source = "req.licenseExpiryDate")
    @Mapping(target = "healthCheckPassed", expression = "java(Boolean.TRUE.equals(req.getHealthCheckPassed()))")
    @Mapping(target = "healthCheckDate", source = "req.healthCheckDate")
    @Mapping(
            target = "safetyTrainingCertified",
            expression = "java(Boolean.TRUE.equals(req.getSafetyTrainingCertified()))")
    @Mapping(
            target = "assignedVehiclePlate",
            expression = "java(MapperTextUtils.normalizeUpper(req.getAssignedVehiclePlate()))")
    @Mapping(target = "assignedHubCode", expression = "java(MapperTextUtils.normalizeUpper(req.getAssignedHubCode()))")
    @Mapping(
            target = "demeritPoints",
            expression = "java(req.getDemeritPoints() != null ? Math.max(0, req.getDemeritPoints()) : 0)")
    @Mapping(
            target = "certificationCode",
            expression = "java(MapperTextUtils.normalizeUpper(req.getCertificationCode()))")
    @Mapping(target = "certificateExpiryDate", source = "req.certificateExpiryDate")
    @Mapping(target = "issuingAuthority", expression = "java(MapperTextUtils.trimOrNull(req.getIssuingAuthority()))")
    @Mapping(target = "inspectionScope", expression = "java(MapperTextUtils.trimOrNull(req.getInspectionScope()))")
    @Mapping(target = "canSignOffCompliance", expression = "java(Boolean.TRUE.equals(req.getCanSignOffCompliance()))")
    @Mapping(target = "isDeleted", constant = "false")
    StaffProfile toEntity(StaffProfileRequest req);

    @BeanMapping(ignoreByDefault = true, nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(
            target = "fullName",
            expression =
                    "java(req.getFullName() != null && !req.getFullName().isBlank() ? req.getFullName().trim() : entity.getFullName())")
    @Mapping(
            target = "username",
            expression =
                    "java(req.getUsername() != null ? MapperTextUtils.trimLowerOrNull(req.getUsername()) : entity.getUsername())")
    @Mapping(
            target = "email",
            expression =
                    "java(req.getEmail() != null && !req.getEmail().isBlank() ? MapperTextUtils.trimLowerOrNull(req.getEmail()) : entity.getEmail())")
    @Mapping(
            target = "phone",
            expression =
                    "java(req.getPhone() != null ? MapperTextUtils.trimOrNull(req.getPhone()) : entity.getPhone())")
    @Mapping(
            target = "roleCode",
            expression =
                    "java(req.getRoleCode() != null && !req.getRoleCode().isBlank() ? MapperTextUtils.normalizeUpper(req.getRoleCode()) : entity.getRoleCode())")
    @Mapping(
            target = "staffCategory",
            expression =
                    "java(MapperTextUtils.resolveStaffCategory(req.getRoleCode() != null && !req.getRoleCode().isBlank() ? req.getRoleCode() : entity.getRoleCode(), req.getStaffCategory()))")
    @Mapping(
            target = "department",
            expression =
                    "java(req.getDepartment() != null && !req.getDepartment().isBlank() ? req.getDepartment().trim() : entity.getDepartment())")
    @Mapping(
            target = "jobTitle",
            expression =
                    "java(req.getJobTitle() != null && !req.getJobTitle().isBlank() ? req.getJobTitle().trim() : entity.getJobTitle())")
    @Mapping(
            target = "contractType",
            expression =
                    "java(req.getContractType() != null && !req.getContractType().isBlank() ? MapperTextUtils.normalizeUpper(req.getContractType()) : entity.getContractType())")
    @Mapping(
            target = "shiftName",
            expression =
                    "java(req.getShiftName() != null && !req.getShiftName().isBlank() ? MapperTextUtils.normalizeUpper(req.getShiftName()) : entity.getShiftName())")
    @Mapping(
            target = "baseSalaryVnd",
            expression =
                    "java(req.getBaseSalaryVnd() != null ? Math.max(0L, req.getBaseSalaryVnd()) : entity.getBaseSalaryVnd())")
    @Mapping(
            target = "hireDate",
            expression = "java(req.getHireDate() != null ? req.getHireDate() : entity.getHireDate())")
    @Mapping(
            target = "status",
            expression =
                    "java(req.getStatus() != null && !req.getStatus().isBlank() ? MapperTextUtils.normalizeUpper(req.getStatus()) : entity.getStatus())")
    @Mapping(
            target = "notes",
            expression =
                    "java(req.getNotes() != null ? MapperTextUtils.trimOrNull(req.getNotes()) : entity.getNotes())")
    @Mapping(
            target = "nationalId",
            expression =
                    "java(req.getNationalId() != null ? MapperTextUtils.trimOrNull(req.getNationalId()) : entity.getNationalId())")
    @Mapping(
            target = "backgroundCheckPassed",
            expression =
                    "java(req.getBackgroundCheckPassed() != null ? req.getBackgroundCheckPassed() : entity.getBackgroundCheckPassed())")
    @Mapping(
            target = "licenseNumber",
            expression =
                    "java(req.getLicenseNumber() != null ? MapperTextUtils.normalizeUpper(req.getLicenseNumber()) : entity.getLicenseNumber())")
    @Mapping(
            target = "dateOfBirth",
            expression = "java(req.getDateOfBirth() != null ? req.getDateOfBirth() : entity.getDateOfBirth())")
    @Mapping(
            target = "licenseClass",
            expression =
                    "java(req.getLicenseClass() != null ? MapperTextUtils.normalizeUpper(req.getLicenseClass()) : entity.getLicenseClass())")
    @Mapping(
            target = "licenseIssueDate",
            expression =
                    "java(req.getLicenseIssueDate() != null ? req.getLicenseIssueDate() : entity.getLicenseIssueDate())")
    @Mapping(
            target = "licenseExpiryDate",
            expression =
                    "java(req.getLicenseExpiryDate() != null ? req.getLicenseExpiryDate() : entity.getLicenseExpiryDate())")
    @Mapping(
            target = "healthCheckPassed",
            expression =
                    "java(req.getHealthCheckPassed() != null ? req.getHealthCheckPassed() : entity.getHealthCheckPassed())")
    @Mapping(
            target = "healthCheckDate",
            expression =
                    "java(req.getHealthCheckDate() != null ? req.getHealthCheckDate() : entity.getHealthCheckDate())")
    @Mapping(
            target = "safetyTrainingCertified",
            expression =
                    "java(req.getSafetyTrainingCertified() != null ? req.getSafetyTrainingCertified() : entity.getSafetyTrainingCertified())")
    @Mapping(
            target = "assignedVehiclePlate",
            expression =
                    "java(req.getAssignedVehiclePlate() != null ? MapperTextUtils.normalizeUpper(req.getAssignedVehiclePlate()) : entity.getAssignedVehiclePlate())")
    @Mapping(
            target = "assignedHubCode",
            expression =
                    "java(req.getAssignedHubCode() != null ? MapperTextUtils.normalizeUpper(req.getAssignedHubCode()) : entity.getAssignedHubCode())")
    @Mapping(
            target = "demeritPoints",
            expression =
                    "java(req.getDemeritPoints() != null ? Math.max(0, req.getDemeritPoints()) : entity.getDemeritPoints())")
    @Mapping(
            target = "certificationCode",
            expression =
                    "java(req.getCertificationCode() != null ? MapperTextUtils.normalizeUpper(req.getCertificationCode()) : entity.getCertificationCode())")
    @Mapping(
            target = "certificateExpiryDate",
            expression =
                    "java(req.getCertificateExpiryDate() != null ? req.getCertificateExpiryDate() : entity.getCertificateExpiryDate())")
    @Mapping(
            target = "issuingAuthority",
            expression =
                    "java(req.getIssuingAuthority() != null ? MapperTextUtils.trimOrNull(req.getIssuingAuthority()) : entity.getIssuingAuthority())")
    @Mapping(
            target = "inspectionScope",
            expression =
                    "java(req.getInspectionScope() != null ? MapperTextUtils.trimOrNull(req.getInspectionScope()) : entity.getInspectionScope())")
    @Mapping(
            target = "canSignOffCompliance",
            expression =
                    "java(req.getCanSignOffCompliance() != null ? req.getCanSignOffCompliance() : entity.getCanSignOffCompliance())")
    void updateEntity(@MappingTarget StaffProfile entity, StaffProfileRequest req);

    @BeanMapping(ignoreByDefault = true, nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(
            target = "verificationStatus",
            expression = "java(MapperTextUtils.normalizeUpper(req.getVerificationStatus()))")
    @Mapping(
            target = "verificationNotes",
            expression =
                    "java(req.getVerificationNotes() != null ? MapperTextUtils.trimOrNull(req.getVerificationNotes()) : entity.getVerificationNotes())")
    @Mapping(
            target = "backgroundCheckPassed",
            expression =
                    "java(req.getBackgroundCheckPassed() != null ? req.getBackgroundCheckPassed() : entity.getBackgroundCheckPassed())")
    @Mapping(
            target = "healthCheckPassed",
            expression =
                    "java(req.getHealthCheckPassed() != null ? req.getHealthCheckPassed() : entity.getHealthCheckPassed())")
    @Mapping(
            target = "healthCheckDate",
            expression =
                    "java(req.getHealthCheckDate() != null ? req.getHealthCheckDate() : entity.getHealthCheckDate())")
    @Mapping(
            target = "safetyTrainingCertified",
            expression =
                    "java(req.getSafetyTrainingCertified() != null ? req.getSafetyTrainingCertified() : entity.getSafetyTrainingCertified())")
    @Mapping(
            target = "canSignOffCompliance",
            expression =
                    "java(req.getCanSignOffCompliance() != null ? req.getCanSignOffCompliance() : entity.getCanSignOffCompliance())")
    @Mapping(
            target = "licenseNumber",
            expression =
                    "java(req.getLicenseNumber() != null ? MapperTextUtils.normalizeUpper(req.getLicenseNumber()) : entity.getLicenseNumber())")
    @Mapping(
            target = "dateOfBirth",
            expression = "java(req.getDateOfBirth() != null ? req.getDateOfBirth() : entity.getDateOfBirth())")
    @Mapping(
            target = "licenseClass",
            expression =
                    "java(req.getLicenseClass() != null ? MapperTextUtils.normalizeUpper(req.getLicenseClass()) : entity.getLicenseClass())")
    @Mapping(
            target = "licenseIssueDate",
            expression =
                    "java(req.getLicenseIssueDate() != null ? req.getLicenseIssueDate() : entity.getLicenseIssueDate())")
    @Mapping(
            target = "licenseExpiryDate",
            expression =
                    "java(req.getLicenseExpiryDate() != null ? req.getLicenseExpiryDate() : entity.getLicenseExpiryDate())")
    @Mapping(
            target = "certificationCode",
            expression =
                    "java(req.getCertificationCode() != null ? MapperTextUtils.normalizeUpper(req.getCertificationCode()) : entity.getCertificationCode())")
    @Mapping(
            target = "certificateExpiryDate",
            expression =
                    "java(req.getCertificateExpiryDate() != null ? req.getCertificateExpiryDate() : entity.getCertificateExpiryDate())")
    @Mapping(
            target = "issuingAuthority",
            expression =
                    "java(req.getIssuingAuthority() != null ? MapperTextUtils.trimOrNull(req.getIssuingAuthority()) : entity.getIssuingAuthority())")
    @Mapping(
            target = "inspectionScope",
            expression =
                    "java(req.getInspectionScope() != null ? MapperTextUtils.trimOrNull(req.getInspectionScope()) : entity.getInspectionScope())")
    void applyVerification(@MappingTarget StaffProfile entity, StaffVerificationRequest req);

    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "id", source = "s.id")
    @Mapping(target = "employeeCode", source = "s.employeeCode")
    @Mapping(target = "fullName", source = "s.fullName")
    @Mapping(target = "username", source = "s.username")
    @Mapping(target = "email", source = "s.email")
    @Mapping(target = "phone", source = "s.phone")
    @Mapping(target = "roleCode", source = "s.roleCode")
    @Mapping(target = "department", source = "s.department")
    @Mapping(target = "jobTitle", source = "s.jobTitle")
    @Mapping(target = "branchId", source = "s.branchId")
    @Mapping(target = "branchCode", source = "s.branchCode")
    @Mapping(target = "branchName", source = "branchName")
    @Mapping(target = "contractType", source = "s.contractType")
    @Mapping(target = "shiftName", source = "s.shiftName")
    @Mapping(target = "baseSalaryVnd", source = "s.baseSalaryVnd")
    @Mapping(target = "hireDate", source = "s.hireDate")
    @Mapping(target = "status", source = "s.status")
    @Mapping(target = "notes", source = "s.notes")
    @Mapping(target = "nationalId", source = "s.nationalId")
    @Mapping(target = "dateOfBirth", source = "s.dateOfBirth")
    @Mapping(target = "staffCategory", source = "s.staffCategory")
    @Mapping(target = "verificationStatus", source = "s.verificationStatus")
    @Mapping(target = "verifiedBy", source = "s.verifiedBy")
    @Mapping(target = "verifiedAt", source = "s.verifiedAt")
    @Mapping(target = "verificationNotes", source = "s.verificationNotes")
    @Mapping(target = "backgroundCheckPassed", source = "s.backgroundCheckPassed")
    @Mapping(target = "licenseNumber", source = "s.licenseNumber")
    @Mapping(target = "licenseClass", source = "s.licenseClass")
    @Mapping(target = "licenseIssueDate", source = "s.licenseIssueDate")
    @Mapping(target = "licenseExpiryDate", source = "s.licenseExpiryDate")
    @Mapping(target = "healthCheckPassed", source = "s.healthCheckPassed")
    @Mapping(target = "healthCheckDate", source = "s.healthCheckDate")
    @Mapping(target = "safetyTrainingCertified", source = "s.safetyTrainingCertified")
    @Mapping(target = "assignedVehiclePlate", source = "s.assignedVehiclePlate")
    @Mapping(target = "assignedHubCode", source = "s.assignedHubCode")
    @Mapping(target = "demeritPoints", source = "s.demeritPoints")
    @Mapping(target = "certificationCode", source = "s.certificationCode")
    @Mapping(target = "certificateExpiryDate", source = "s.certificateExpiryDate")
    @Mapping(target = "issuingAuthority", source = "s.issuingAuthority")
    @Mapping(target = "inspectionScope", source = "s.inspectionScope")
    @Mapping(target = "canSignOffCompliance", source = "s.canSignOffCompliance")
    @Mapping(target = "isDeleted", source = "s.isDeleted")
    @Mapping(target = "deletedAt", source = "s.deletedAt")
    @Mapping(target = "deletedBy", source = "s.deletedBy")
    @Mapping(target = "createdAt", source = "s.createdAt")
    @Mapping(target = "updatedAt", source = "s.updatedAt")
    StaffProfileResponse toResponse(StaffProfile s, String branchName);
}
