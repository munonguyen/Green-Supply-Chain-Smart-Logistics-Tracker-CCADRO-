package com.ccadro.identity.service;

import org.springframework.stereotype.Component;

import com.ccadro.identity.entity.StaffProfile;
import com.ccadro.identity.exception.AppException;
import com.ccadro.identity.exception.ErrorCode;
import com.ccadro.identity.repository.custom.StaffDriverLinkRepositoryCustom;

import lombok.RequiredArgsConstructor;

/** Links an approved driver dossier to a real Identity account and its Asset profile. */
@Component
@RequiredArgsConstructor
public class StaffDriverLink {
    private final StaffDriverLinkRepositoryCustom queries;

    public void link(StaffProfile staff) {
        String account = staff.getUsername();
        if (account == null || account.isBlank()) throw invalid("Cần nhập tên đăng nhập của tài xế");
        var accounts = queries.lockUsers(account);
        if (accounts.size() != 1) throw invalid("Cần tài khoản DRIVER đang hoạt động");
        String username = accounts.get(0);
        if (Boolean.TRUE.equals(queries.existsStaffProfiles(staff.getId(), username))) {
            throw invalid("Tài khoản đang gắn với hồ sơ nhân sự tài xế khác");
        }
        var linked = queries.findDriver(username);
        if (linked.size() > 1) throw invalid("Tài khoản đang gắn với nhiều hồ sơ đội xe");
        if (!linked.isEmpty()) {
            synchronize(staff, username);
            return;
        }
        int result = queries.insertDriver(staff.getEmployeeCode(), staff.getFullName(), username);
        if (result != 1 && result != 2) throw invalid("Mã tài xế đang thuộc hồ sơ khác hoặc đã bị khóa");
        synchronize(staff, username);
    }

    private void synchronize(StaffProfile staff, String username) {
        queries.updateDriver(
                staff.getFullName(),
                staff.getLicenseClass(),
                staff.getLicenseNumber(),
                staff.getLicenseIssueDate().toString(),
                staff.getLicenseExpiryDate().toString(),
                staff.getDateOfBirth().toString(),
                username);
    }

    private AppException invalid(String message) {
        return new AppException(ErrorCode.INVALID_REQUEST_ARGUMENT, message);
    }
}
