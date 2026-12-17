package com.ccadro.identity.service;

import java.time.Instant;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.identity.dto.request.ProvisionHubAccountRequest;
import com.ccadro.identity.entity.HubAuthAuditLog;
import com.ccadro.identity.entity.HubIamAccount;
import com.ccadro.identity.entity.Role;
import com.ccadro.identity.entity.User;
import com.ccadro.identity.exception.AppException;
import com.ccadro.identity.exception.ErrorCode;
import com.ccadro.identity.repository.HubAuthAuditLogRepository;
import com.ccadro.identity.repository.HubIamAccountRepository;
import com.ccadro.identity.repository.RoleRepository;
import com.ccadro.identity.repository.UserRepository;
import com.ccadro.identity.security.HubScopePolicy;
import com.ccadro.identity.security.IdentityAccess;
import com.ccadro.identity.security.IdentityPrincipal;
import com.ccadro.pagination.utils.TextSearchUtils;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class HubIamAccountService {

    private static final Set<String> HUB_ROLES =
            Set.of("OPERATOR", "DRIVER", "HUB_MANAGER", "HUB_SHIPPER", "HUB_AUDITOR");
    private static final int MIN_PASSWORD_LENGTH = 3;

    HubIamAccountRepository hubIamAccountRepository;
    HubAuthAuditLogRepository auditLogRepository;
    UserRepository userRepository;
    RoleRepository roleRepository;
    PasswordEncoder passwordEncoder;

    AuthenticationService authenticationService;

    @PreAuthorize(IdentityAccess.HUB_READ)
    public List<HubIamAccount> getAccountsByHubScope(String requestedHubCode, IdentityPrincipal caller) {
        return getAccountsByHubScope(requestedHubCode, null, false, caller);
    }

    @PreAuthorize(IdentityAccess.HUB_READ)
    public List<HubIamAccount> getAccountsByHubScope(
            String requestedHubCode, String q, boolean includeDeleted, IdentityPrincipal caller) {
        boolean isAdmin = caller.isAdmin();
        List<HubIamAccount> scoped;
        if (!isAdmin) {
            if (caller.hubCode() == null || caller.hubCode().isBlank()) {
                throw new AppException(ErrorCode.UNAUTHORIZED, "Tài khoản chưa được gắn Trụ sở (assignedHubCode).");
            }
            if (requestedHubCode != null
                    && !requestedHubCode.isBlank()
                    && !requestedHubCode
                            .trim()
                            .equalsIgnoreCase(caller.hubCode().trim())) {
                recordAudit(
                        "GATEWAY_CALLER",
                        String.join(" ", caller.authorities()),
                        caller.hubCode(),
                        "CROSS_HUB_FORBIDDEN",
                        403,
                        "Từ chối xem danh sách tài khoản của Trụ sở " + requestedHubCode + " (Caller thuộc "
                                + caller.hubCode() + ")");
                throw new AppException(
                        ErrorCode.UNAUTHORIZED, "Bạn chỉ được xem danh bạ tài khoản thuộc Trụ sở " + caller.hubCode());
            }
            scoped = hubIamAccountRepository.findByAssignedHubCodeOrderByAccountCodeAsc(
                    caller.hubCode().trim());
        } else if (requestedHubCode != null
                && !requestedHubCode.isBlank()
                && !"ALL".equalsIgnoreCase(requestedHubCode)) {
            scoped = hubIamAccountRepository.findByAssignedHubCodeOrderByAccountCodeAsc(requestedHubCode.trim());
        } else {
            scoped = hubIamAccountRepository.findAllByOrderByAccountCodeAsc();
        }

        List<HubIamAccount> activeFiltered = scoped.stream()
                .filter(acc -> includeDeleted || !Boolean.TRUE.equals(acc.getIsDeleted()))
                .toList();

        return TextSearchUtils.filterAndRank(
                activeFiltered,
                q,
                acc -> List.of(
                        new TextSearchUtils.WeightedField(acc.getUsername(), 5.0),
                        new TextSearchUtils.WeightedField(acc.getAccountCode(), 4.5),
                        new TextSearchUtils.WeightedField(acc.getFullName(), 4.0),
                        new TextSearchUtils.WeightedField(acc.getEmail(), 3.0),
                        new TextSearchUtils.WeightedField(acc.getFunctionalRole(), 2.5),
                        new TextSearchUtils.WeightedField(acc.getAssignedHubCode(), 3.0),
                        new TextSearchUtils.WeightedField(acc.getAssignedShipperCode(), 3.0),
                        new TextSearchUtils.WeightedField(acc.getScopeSummary(), 1.5)));
    }

    @PreAuthorize(IdentityAccess.HUB_READ)
    public List<HubAuthAuditLog> getAuditLogs(String requestedHubCode, IdentityPrincipal caller) {
        boolean isAdmin = caller.isAdmin();
        if (!isAdmin) {
            if (caller.hubCode() == null || caller.hubCode().isBlank()) {
                throw new AppException(ErrorCode.UNAUTHORIZED, "Tài khoản chưa được gắn Trụ sở (assignedHubCode).");
            }
            return auditLogRepository.findTop50ByHubCodeOrderByCreatedAtDesc(
                    caller.hubCode().trim());
        }
        if (requestedHubCode != null && !requestedHubCode.isBlank() && !"ALL".equalsIgnoreCase(requestedHubCode)) {
            return auditLogRepository.findTop50ByHubCodeOrderByCreatedAtDesc(requestedHubCode.trim());
        }
        return auditLogRepository.findTop50ByOrderByCreatedAtDesc();
    }

    @Transactional
    @PreAuthorize(IdentityAccess.HUB_WRITE)
    public HubIamAccount provisionAccount(ProvisionHubAccountRequest request, IdentityPrincipal caller) {
        String requested = request.getFunctionalRole().trim().toUpperCase(Locale.ROOT);
        String role =
                switch (requested) {
                    case "OPERATOR" -> "HUB_MANAGER";
                    case "DRIVER" -> "HUB_SHIPPER";
                    default -> requested;
                };
        if (!HUB_ROLES.contains(role)) {
            throw new AppException(
                    ErrorCode.INVALID_REQUEST_ARGUMENT,
                    "Vai trò tài khoản Trụ sở phải thuộc: OPERATOR, DRIVER, HUB_MANAGER, HUB_SHIPPER, HUB_AUDITOR");
        }

        boolean isAdmin = caller.isAdmin();

        String hubCode = request.getAssignedHubCode().trim().toUpperCase(Locale.ROOT);
        if (!isAdmin && "HUB_MANAGER".equals(role)) {
            throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ quản trị viên được cấp quyền trưởng bưu cục.");
        }
        if (!isAdmin
                && (caller.hubCode() == null
                        || caller.hubCode().isBlank()
                        || !caller.hubCode().equalsIgnoreCase(hubCode))) {
            throw new AppException(
                    ErrorCode.UNAUTHORIZED,
                    "Vi phạm cô lập Trụ sở: Điều hành Trụ sở " + caller.hubCode()
                            + " không được cấp tài khoản cho Trụ sở " + hubCode);
        }

        if (("HUB_SHIPPER".equals(role) || "DRIVER".equals(role))
                && (request.getAssignedShipperCode() == null
                        || request.getAssignedShipperCode().isBlank())) {
            throw new AppException(
                    ErrorCode.INVALID_REQUEST_ARGUMENT,
                    "Tài khoản Shipper/Tài xế bưu cục bắt buộc gắn mã Shipper nội khu (ví dụ: SHP-BN-001).");
        }

        if (request.getPassword() == null || request.getPassword().trim().length() < MIN_PASSWORD_LENGTH) {
            throw new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, "Mật khẩu phải có tối thiểu 3 ký tự.");
        }

        String cleanUsername = request.getUsername().trim().toLowerCase(Locale.ROOT);
        String cleanEmail = request.getEmail().trim().toLowerCase(Locale.ROOT);

        if (userRepository.existsByUsername(cleanUsername)
                || hubIamAccountRepository.existsByUsernameIgnoreCase(cleanUsername)) {
            throw new AppException(ErrorCode.USER_EXISTED, "Tên đăng nhập @" + cleanUsername + " đã tồn tại.");
        }
        if (userRepository.existsByEmail(cleanEmail) || hubIamAccountRepository.existsByEmailIgnoreCase(cleanEmail)) {
            throw new AppException(ErrorCode.USER_EXISTED, "Email " + cleanEmail + " đã được sử dụng.");
        }

        String encodedPassword = passwordEncoder.encode(request.getPassword());
        Role roleEntity = roleRepository
                .findById(role)
                .orElseThrow(() -> new AppException(ErrorCode.ROLE_NOT_FOUND, "Không tìm thấy role: " + role));

        String[] parts = request.getFullName().trim().split("\\s+");
        String firstName = parts.length > 0 ? parts[parts.length - 1] : cleanUsername;
        String lastName = parts.length > 1 ? String.join(" ", Arrays.copyOf(parts, parts.length - 1)) : hubCode;

        User savedUser = userRepository.save(User.builder()
                .username(cleanUsername)
                .password(encodedPassword)
                .email(cleanEmail)
                .firstName(firstName)
                .lastName(lastName)
                .status("ACTIVE")
                .assignedHubCode(hubCode)
                .assignedShipperCode(
                        request.getAssignedShipperCode() != null
                                        && !request.getAssignedShipperCode().isBlank()
                                ? request.getAssignedShipperCode().trim().toUpperCase(Locale.ROOT)
                                : null)
                .roles(new HashSet<>(Set.of(roleEntity)))
                .passwordChangedAt(Instant.now())
                .build());

        String shipperCode = savedUser.getAssignedShipperCode();
        String accountCode = "ACC-" + hubCode.replace("HUB-", "") + "-"
                + (cleanUsername.length() > 6 ? cleanUsername.substring(cleanUsername.length() - 4) : cleanUsername)
                        .toUpperCase(Locale.ROOT)
                + "-" + String.format("%02d", (int) (Math.abs(System.currentTimeMillis()) % 99));

        boolean isMgr = "HUB_MANAGER".equals(role) || "OPERATOR".equals(role);
        boolean isShipper = "HUB_SHIPPER".equals(role) || "DRIVER".equals(role);
        boolean isAuditor = "HUB_AUDITOR".equals(role);

        HubIamAccount iamAccount = hubIamAccountRepository.save(HubIamAccount.builder()
                .accountCode(accountCode)
                .userId(savedUser.getId())
                .username(cleanUsername)
                .passwordHash(encodedPassword)
                .passwordAlgo("BCRYPT-10")
                .fullName(request.getFullName().trim())
                .email(cleanEmail)
                .phone(request.getPhone() != null ? request.getPhone().trim() : null)
                .functionalRole(role)
                .assignedHubCode(hubCode)
                .assignedShipperCode(shipperCode)
                .scopeSummary(
                        request.getScopeSummary() != null
                                        && !request.getScopeSummary().isBlank()
                                ? request.getScopeSummary().trim()
                                : "Phân quyền " + role + " trực thuộc " + hubCode)
                .canIngestManifest(isMgr)
                .canAssignCodeRange(isMgr)
                .canSubmitPhotoPod(isMgr || isShipper)
                .canManageAccounts(isMgr)
                .readOnlyAudit(isAuditor)
                .status("ACTIVE")
                .createdBy(
                        caller.username() != null && !caller.username().isBlank() ? caller.username() : "HUB_IAM_ADMIN")
                .build());

        recordAudit(
                cleanUsername,
                role,
                hubCode,
                "ACCOUNT_PROVISIONED",
                201,
                "Cấp tài khoản " + accountCode + " (@" + cleanUsername + ", role=" + role + ") bởi "
                        + iamAccount.getCreatedBy());

        return iamAccount;
    }

    @Transactional
    @PreAuthorize(IdentityAccess.HUB_WRITE)
    public HubIamAccount toggleStatus(String username, String status, IdentityPrincipal caller) {
        HubIamAccount account = hubIamAccountRepository
                .findByUsernameIgnoreCase(username.trim())
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        if ("admin".equalsIgnoreCase(account.getUsername())) {
            throw new AppException(ErrorCode.UNAUTHORIZED, "Không thể khóa tài khoản Root Admin.");
        }
        boolean isAdmin = caller.isAdmin();
        if (!isAdmin
                && (caller.hubCode() == null
                        || caller.hubCode().isBlank()
                        || !caller.hubCode().equalsIgnoreCase(account.getAssignedHubCode()))) {
            throw new AppException(ErrorCode.UNAUTHORIZED, "Không thể khóa/mở khóa tài khoản thuộc Trụ sở khác.");
        }

        String nextStatus = "LOCKED".equalsIgnoreCase(status) ? "LOCKED" : "ACTIVE";
        account.setStatus(nextStatus);
        account.setUpdatedAt(Instant.now());
        if ("ACTIVE".equals(nextStatus)) {
            account.setFailedLoginAttempts(0);
            account.setLockedUntil(null);
        }
        hubIamAccountRepository.save(account);

        userRepository.findByUsername(account.getUsername()).ifPresent(u -> {
            u.setStatus(nextStatus);
            if ("ACTIVE".equals(nextStatus)) {
                u.setFailedLoginAttempts(0);
                u.setLockedUntil(null);
            }
            userRepository.save(u);
        });

        if (!"ACTIVE".equals(nextStatus)) {
            authenticationService.revokeAllSessionsForUser(account.getUsername(), "HUB_ACCOUNT_LOCKED");
        }

        recordAudit(
                account.getUsername(),
                account.getFunctionalRole(),
                account.getAssignedHubCode(),
                "STATUS_TOGGLED",
                200,
                "Đổi trạng thái @" + account.getUsername() + " → " + nextStatus + " bởi "
                        + (caller.username() != null ? caller.username() : "ADMIN"));

        return account;
    }

    @Transactional
    @PreAuthorize(IdentityAccess.HUB_WRITE)
    public HubIamAccount softDeleteAccount(String username, IdentityPrincipal caller) {
        HubIamAccount account = hubIamAccountRepository
                .findByUsernameIgnoreCase(username.trim())
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        if ("admin".equalsIgnoreCase(account.getUsername())) {
            throw new AppException(ErrorCode.UNAUTHORIZED, "Không thể xóa mềm tài khoản Root Admin.");
        }
        authorizeMutation(account, caller, "xóa mềm");

        Instant now = Instant.now();
        String actor = caller.username() != null && !caller.username().isBlank() ? caller.username() : "ADMIN";
        account.setIsDeleted(true);
        account.setDeletedAt(now);
        account.setDeletedBy(actor);
        account.setStatus("DELETED");
        account.setUpdatedAt(now);
        hubIamAccountRepository.save(account);

        userRepository.findByUsername(account.getUsername()).ifPresent(u -> {
            u.setIsDeleted(true);
            u.setDeletedAt(now);
            u.setDeletedBy(actor);
            u.setStatus("DELETED");
            u.setUpdatedAt(now);
            userRepository.save(u);
        });

        authenticationService.revokeAllSessionsForUser(account.getUsername(), "HUB_ACCOUNT_SOFT_DELETED");

        recordAudit(
                account.getUsername(),
                account.getFunctionalRole(),
                account.getAssignedHubCode(),
                "ACCOUNT_SOFT_DELETED",
                200,
                "Xóa mềm @" + account.getUsername() + " bởi " + actor);
        return account;
    }

    @Transactional
    @PreAuthorize(IdentityAccess.HUB_WRITE)
    public HubIamAccount restoreAccount(String username, IdentityPrincipal caller) {
        HubIamAccount account = hubIamAccountRepository
                .findByUsernameIgnoreCase(username.trim())
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        authorizeMutation(account, caller, "khôi phục");

        Instant now = Instant.now();
        String actor = caller.username() != null && !caller.username().isBlank() ? caller.username() : "ADMIN";
        account.setIsDeleted(false);
        account.setDeletedAt(null);
        account.setDeletedBy(null);
        account.setStatus("ACTIVE");
        account.setFailedLoginAttempts(0);
        account.setLockedUntil(null);
        account.setUpdatedAt(now);
        hubIamAccountRepository.save(account);

        userRepository.findByUsername(account.getUsername()).ifPresent(u -> {
            u.setIsDeleted(false);
            u.setDeletedAt(null);
            u.setDeletedBy(null);
            u.setStatus("ACTIVE");
            u.setFailedLoginAttempts(0);
            u.setLockedUntil(null);
            u.setUpdatedAt(now);
            userRepository.save(u);
        });

        recordAudit(
                account.getUsername(),
                account.getFunctionalRole(),
                account.getAssignedHubCode(),
                "ACCOUNT_RESTORED",
                200,
                "Khôi phục tài khoản @" + account.getUsername() + " bởi " + actor);
        return account;
    }

    private void authorizeMutation(HubIamAccount account, IdentityPrincipal caller, String actionLabel) {
        HubScopePolicy.resolve(account.getAssignedHubCode(), caller);
    }

    @Transactional
    public void recordAudit(
            String username, String role, String hubCode, String eventType, int httpStatus, String detail) {
        try {
            auditLogRepository.save(HubAuthAuditLog.builder()
                    .username(username != null ? username : "anonymous")
                    .functionalRole(role)
                    .hubCode(hubCode)
                    .eventType(eventType)
                    .httpStatus(httpStatus)
                    .detail(detail)
                    .build());
        } catch (Exception ex) {
            log.warn("Unable to write hub_auth_audit_logs: {}", ex.getMessage());
        }
    }
}
