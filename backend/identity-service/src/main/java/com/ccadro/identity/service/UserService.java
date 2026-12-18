package com.ccadro.identity.service;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.identity.dto.request.UserCreationRequest;
import com.ccadro.identity.dto.request.UserUpdateRequest;
import com.ccadro.identity.dto.response.UserDirectoryEntry;
import com.ccadro.identity.dto.response.UserResponse;
import com.ccadro.identity.entity.BusinessRole;
import com.ccadro.identity.entity.Company;
import com.ccadro.identity.entity.Role;
import com.ccadro.identity.entity.User;
import com.ccadro.identity.exception.AppException;
import com.ccadro.identity.exception.ErrorCode;
import com.ccadro.identity.mapper.UserMapper;
import com.ccadro.identity.repository.CompanyRepository;
import com.ccadro.identity.repository.HubIamAccountRepository;
import com.ccadro.identity.repository.RoleRepository;
import com.ccadro.identity.repository.UserRepository;
import com.ccadro.identity.security.IdentityPrincipal;
import com.ccadro.identity.validation.PasswordPolicy;
import com.ccadro.pagination.utils.TextSearchUtils;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class UserService {
    UserRepository userRepository;
    HubIamAccountRepository hubIamAccountRepository;
    RoleRepository roleRepository;
    CompanyRepository companyRepository;
    UserMapper userMapper;
    PasswordEncoder passwordEncoder;

    AuthenticationService authenticationService;

    @Transactional(readOnly = true)
    public List<?> getVisibleUsers(String query, boolean includeDeleted, IdentityPrincipal caller) {
        var rows = getUsers(query, caller.isAdmin() && includeDeleted);
        return caller.isAdmin()
                ? rows
                : rows.stream().map(UserDirectoryEntry::from).toList();
    }

    @Transactional
    public UserResponse updateOwnProfile(String username, UserUpdateRequest input) {
        UserResponse owner = getUserByUsername(username);
        return updateUser(owner.getId(), userMapper.toOwnProfileUpdate(input), username);
    }

    @Transactional
    public UserResponse createUser(UserCreationRequest request) {
        if (userRepository.existsByUsername(request.getUsername())) {
            throw new AppException(ErrorCode.USER_EXISTED, "Tên đăng nhập đã tồn tại trong hệ thống");
        }
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new AppException(ErrorCode.USER_EXISTED, "Địa chỉ email đã được sử dụng");
        }

        User user = userMapper.toEntity(request);
        PasswordPolicy.require(request.getPassword());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        applyCompanyResolution(
                user, request.getCompanyId(), request.getCompanyName(), request.getCustomerId(), request.getTaxCode());

        Set<String> requested = request.getRoles();
        user.setRoles(resolveAssignment(requested == null || requested.isEmpty() ? Set.of("CUSTOMER") : requested));

        user = userRepository.save(user);
        return userMapper.toResponse(user);
    }

    private Set<Role> resolveAssignment(Set<String> requested) {
        if (requested.size() != 1) {
            throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, "Chọn một phạm vi nghiệp vụ cho tài khoản.");
        }
        String raw = requested.iterator().next();
        String profile = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        if (!BusinessRole.isCoreProfile(profile)) {
            throw new AppException(
                    ErrorCode.ROLE_NOT_FOUND,
                    "Chỉ cấp một trong năm vai trò ADMIN, OPERATOR, REVIEWER, DRIVER, CUSTOMER.");
        }
        return new HashSet<>(
                Set.of(roleRepository.findById(profile).orElseThrow(() -> new AppException(ErrorCode.ROLE_NOT_FOUND))));
    }

    @Transactional
    public UserResponse updateUser(UUID id, UserUpdateRequest request, String callerUsername) {
        User user = userRepository.findById(id).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        boolean isRootAdmin = "admin".equalsIgnoreCase(user.getUsername());

        if (request.getEmail() != null && !request.getEmail().isBlank()) {
            String nextEmail = request.getEmail().trim();
            if (!nextEmail.equalsIgnoreCase(user.getEmail()) && userRepository.existsByEmail(nextEmail)) {
                throw new AppException(ErrorCode.USER_EXISTED, "Địa chỉ email đã được sử dụng bởi tài khoản khác.");
            }
            user.setEmail(nextEmail);
        }
        if (request.getFirstName() != null)
            user.setFirstName(request.getFirstName().trim());
        if (request.getLastName() != null)
            user.setLastName(request.getLastName().trim());
        if (request.getPhoneNumber() != null)
            user.setPhoneNumber(request.getPhoneNumber().trim());
        if (request.getJobTitle() != null)
            user.setJobTitle(request.getJobTitle().trim());
        if (request.getDepartment() != null)
            user.setDepartment(request.getDepartment().trim());
        if (request.getNationalId() != null)
            user.setNationalId(request.getNationalId().trim());
        if (request.getWorkAddress() != null)
            user.setWorkAddress(request.getWorkAddress().trim());
        if (request.getNotes() != null) user.setNotes(request.getNotes().trim());
        if (request.getAssignedHubCode() != null)
            user.setAssignedHubCode(request.getAssignedHubCode().trim());
        if (request.getAssignedShipperCode() != null)
            user.setAssignedShipperCode(request.getAssignedShipperCode().trim());
        if (request.getKycStatus() != null && !request.getKycStatus().isBlank()) {
            user.setKycStatus(request.getKycStatus().trim().toUpperCase(Locale.ROOT));
        }

        if (request.getCompanyId() != null
                || request.getCompanyName() != null
                || request.getCustomerId() != null
                || request.getTaxCode() != null) {
            applyCompanyResolution(
                    user,
                    request.getCompanyId(),
                    request.getCompanyName(),
                    request.getCustomerId(),
                    request.getTaxCode());
        }

        if (request.getStatus() != null && !request.getStatus().isBlank()) {
            String nextStatus = request.getStatus().trim().toUpperCase(Locale.ROOT);
            if (isRootAdmin && !"ACTIVE".equals(nextStatus)) {
                throw new AppException(ErrorCode.UNAUTHORIZED, "Không thể khóa hoặc vô hiệu hóa tài khoản Root Admin.");
            }
            user.setStatus(nextStatus);
            if ("ACTIVE".equals(nextStatus)) {
                user.setFailedLoginAttempts(0);
                user.setLockedUntil(null);
            } else {
                authenticationService.revokeAllSessionsForUser(user.getUsername(), "ADMIN_LOCKED_ACCOUNT");
            }
        }

        if (request.getRoles() != null && !request.getRoles().isEmpty()) {
            Set<String> normalizedRoles = request.getRoles().stream()
                    .map(r -> r == null ? "" : r.trim().toUpperCase(Locale.ROOT))
                    .collect(Collectors.toSet());
            if (isRootAdmin && !normalizedRoles.contains("ADMIN")) {
                throw new AppException(ErrorCode.UNAUTHORIZED, "Không thể gỡ quyền ADMIN khỏi tài khoản Root Admin.");
            }
            Set<String> current = user.getRoles().stream().map(Role::getName).collect(Collectors.toSet());
            if (!current.equals(normalizedRoles)) {
                user.setRoles(resolveAssignment(normalizedRoles));
                authenticationService.revokeAllSessionsForUser(user.getUsername(), "PROFILE_CHANGED");
            }
        }

        user.setUpdatedAt(Instant.now());
        User saved = userRepository.save(user);
        syncMirrorHubIam(saved);
        return userMapper.toResponse(saved);
    }

    @Transactional
    public UserResponse unlockUser(UUID id, String callerUsername) {
        User user = userRepository.findById(id).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        user.setStatus("ACTIVE");
        user.setUpdatedAt(Instant.now());
        User saved = userRepository.save(user);
        syncMirrorHubIam(saved);
        log.info("Admin {} unlocked account {}", callerUsername, saved.getUsername());
        return userMapper.toResponse(saved);
    }

    @Transactional
    public UserResponse resetUserPassword(UUID id, String newPassword, String callerUsername) {
        User user = userRepository.findById(id).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        Instant now = Instant.now();
        PasswordPolicy.require(newPassword);
        user.setPassword(passwordEncoder.encode(newPassword));
        user.setPasswordChangedAt(now);
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        user.setStatus("ACTIVE");
        user.setUpdatedAt(now);
        User saved = userRepository.save(user);
        if (hubIamAccountRepository != null) {
            hubIamAccountRepository
                    .findByUsernameIgnoreCase(saved.getUsername())
                    .ifPresent(acc -> {
                        acc.setPasswordHash(saved.getPassword());
                        acc.setFailedLoginAttempts(0);
                        acc.setLockedUntil(null);
                        acc.setStatus("ACTIVE");
                        acc.setUpdatedAt(now);
                        hubIamAccountRepository.save(acc);
                    });
        }
        log.info("Admin {} reset password for account {}", callerUsername, saved.getUsername());
        return userMapper.toResponse(saved);
    }

    private void applyCompanyResolution(
            User user, UUID companyId, String companyName, String customerId, String taxCode) {
        if (companyId != null && companyRepository != null) {
            Company company = companyRepository
                    .findById(companyId)
                    .orElseThrow(() ->
                            new AppException(ErrorCode.USER_NOT_EXISTED, "Không tìm thấy hồ sơ công ty: " + companyId));
            user.setCompanyId(company.getId());
            user.setCompanyName(company.getCompanyName());
            user.setCustomerId(company.getCompanyCode());
            user.setTaxCode(company.getTaxCode());
            return;
        }
        if (companyName != null) user.setCompanyName(companyName.trim());
        if (customerId != null) user.setCustomerId(customerId.trim().toUpperCase(Locale.ROOT));
        if (taxCode != null) user.setTaxCode(taxCode.trim());
    }

    private void syncMirrorHubIam(User saved) {
        if (hubIamAccountRepository == null) return;
        hubIamAccountRepository.findByUsernameIgnoreCase(saved.getUsername()).ifPresent(acc -> {
            acc.setStatus(saved.getStatus());
            acc.setFailedLoginAttempts(saved.getFailedLoginAttempts());
            acc.setLockedUntil(saved.getLockedUntil());
            if (saved.getAssignedHubCode() != null) acc.setAssignedHubCode(saved.getAssignedHubCode());
            if (saved.getAssignedShipperCode() != null) acc.setAssignedShipperCode(saved.getAssignedShipperCode());
            acc.setUpdatedAt(Instant.now());
            hubIamAccountRepository.save(acc);
        });
    }

    public List<UserResponse> getUsers() {
        return getUsers(null, false);
    }

    public List<UserResponse> getUsers(String q, boolean includeDeleted) {
        List<User> filtered = userRepository.findAll().stream()
                .filter(u -> includeDeleted || !Boolean.TRUE.equals(u.getIsDeleted()))
                .toList();

        List<User> ranked = TextSearchUtils.filterAndRank(
                filtered,
                q,
                u -> List.of(
                        new TextSearchUtils.WeightedField(u.getUsername(), 5.0),
                        new TextSearchUtils.WeightedField(u.getEmail(), 3.5),
                        new TextSearchUtils.WeightedField(u.getPhoneNumber(), 3.0),
                        new TextSearchUtils.WeightedField(
                                (u.getLastName() != null ? u.getLastName() : "") + " "
                                        + (u.getFirstName() != null ? u.getFirstName() : ""),
                                4.0),
                        new TextSearchUtils.WeightedField(u.getJobTitle(), 2.5),
                        new TextSearchUtils.WeightedField(u.getDepartment(), 2.5),
                        new TextSearchUtils.WeightedField(u.getCompanyName(), 3.5),
                        new TextSearchUtils.WeightedField(u.getCustomerId(), 3.5),
                        new TextSearchUtils.WeightedField(u.getTaxCode(), 3.0),
                        new TextSearchUtils.WeightedField(u.getAssignedHubCode(), 3.0),
                        new TextSearchUtils.WeightedField(u.getAssignedShipperCode(), 3.0),
                        new TextSearchUtils.WeightedField(
                                u.getRoles() != null
                                        ? u.getRoles().stream()
                                                .map(Role::getName)
                                                .collect(Collectors.joining(" "))
                                        : "",
                                2.5),
                        new TextSearchUtils.WeightedField(u.getStatus(), 1.5)));
        return ranked.stream().map(userMapper::toResponse).toList();
    }

    public UserResponse getUser(UUID id) {
        return userMapper.toResponse(
                userRepository.findById(id).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED)));
    }

    public UserResponse getUserByUsername(String username) {
        return userMapper.toResponse(userRepository
                .findByUsername(username)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED)));
    }

    public UserResponse softDeleteUser(UUID id, String callerUsername) {
        User user = userRepository.findById(id).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        if ("admin".equalsIgnoreCase(user.getUsername())) {
            throw new AppException(ErrorCode.UNAUTHORIZED, "Không thể xóa mềm tài khoản Root Admin hệ thống.");
        }
        Instant now = Instant.now();
        String actor = callerUsername != null && !callerUsername.isBlank() ? callerUsername : "ADMIN";
        user.setIsDeleted(true);
        user.setDeletedAt(now);
        user.setDeletedBy(actor);
        user.setStatus("DELETED");
        user.setUpdatedAt(now);
        User saved = userRepository.save(user);
        hubIamAccountRepository.findByUsernameIgnoreCase(user.getUsername()).ifPresent(acc -> {
            acc.setIsDeleted(true);
            acc.setDeletedAt(now);
            acc.setDeletedBy(actor);
            acc.setStatus("DELETED");
            acc.setUpdatedAt(now);
            hubIamAccountRepository.save(acc);
        });

        authenticationService.revokeAllSessionsForUser(user.getUsername(), "ADMIN_SOFT_DELETED");

        return userMapper.toResponse(saved);
    }

    public UserResponse restoreUser(UUID id) {
        User user = userRepository.findById(id).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        Instant now = Instant.now();
        user.setIsDeleted(false);
        user.setDeletedAt(null);
        user.setDeletedBy(null);
        user.setStatus("ACTIVE");
        user.setUpdatedAt(now);
        User saved = userRepository.save(user);
        hubIamAccountRepository.findByUsernameIgnoreCase(user.getUsername()).ifPresent(acc -> {
            acc.setIsDeleted(false);
            acc.setDeletedAt(null);
            acc.setDeletedBy(null);
            acc.setStatus("ACTIVE");
            acc.setUpdatedAt(now);
            hubIamAccountRepository.save(acc);
        });
        return userMapper.toResponse(saved);
    }
}
