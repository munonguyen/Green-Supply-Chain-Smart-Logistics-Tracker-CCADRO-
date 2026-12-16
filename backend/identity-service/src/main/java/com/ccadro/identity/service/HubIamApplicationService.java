package com.ccadro.identity.service;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import com.ccadro.identity.dto.request.HubAccountStatusRequest;
import com.ccadro.identity.dto.request.ProvisionHubAccountRequest;
import com.ccadro.identity.dto.response.HubIamAccountResponse;
import com.ccadro.identity.entity.HubAuthAuditLog;
import com.ccadro.identity.mapper.HubIamAccountMapper;
import com.ccadro.identity.security.IdentityAccess;
import com.ccadro.identity.security.IdentityPrincipal;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@PreAuthorize(IdentityAccess.HUB_READ)
public class HubIamApplicationService {
    HubIamAccountService hubIamAccountService;
    HubIamAccountMapper accountMapper;

    public List<HubIamAccountResponse> getHubAccounts(
            String hubCode, String q, boolean includeDeleted, IdentityPrincipal caller) {
        return hubIamAccountService.getAccountsByHubScope(hubCode, q, includeDeleted, caller).stream()
                .map(accountMapper::toResponse)
                .toList();
    }

    @PreAuthorize(IdentityAccess.HUB_WRITE)
    public HubIamAccountResponse softDeleteHubAccount(String username, IdentityPrincipal caller) {
        return accountMapper.toResponse(hubIamAccountService.softDeleteAccount(username, caller));
    }

    @PreAuthorize(IdentityAccess.HUB_WRITE)
    public HubIamAccountResponse restoreHubAccount(String username, IdentityPrincipal caller) {
        return accountMapper.toResponse(hubIamAccountService.restoreAccount(username, caller));
    }

    @PreAuthorize(IdentityAccess.HUB_WRITE)
    public HubIamAccountResponse provisionHubAccount(ProvisionHubAccountRequest request, IdentityPrincipal caller) {
        return accountMapper.toResponse(hubIamAccountService.provisionAccount(request, caller));
    }

    @PreAuthorize(IdentityAccess.HUB_WRITE)
    public HubIamAccountResponse updateHubAccountStatus(
            String username, HubAccountStatusRequest request, IdentityPrincipal caller) {
        return accountMapper.toResponse(hubIamAccountService.toggleStatus(username, request.status(), caller));
    }

    public List<HubAuthAuditLog> getHubAuthAuditLogs(String hubCode, IdentityPrincipal caller) {
        return hubIamAccountService.getAuditLogs(hubCode, caller);
    }
}
