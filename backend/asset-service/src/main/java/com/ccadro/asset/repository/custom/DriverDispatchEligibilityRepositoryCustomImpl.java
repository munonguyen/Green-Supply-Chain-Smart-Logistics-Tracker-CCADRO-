package com.ccadro.asset.repository.custom;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.ccadro.asset.dto.response.DriverDispatchAssessment;
import com.ccadro.database.utils.SqlValues;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class DriverDispatchEligibilityRepositoryCustomImpl implements DriverDispatchEligibilityRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public List<DriverDispatchAssessment> findDriverDispatchQualification(Object[] parameters, UUID driverId) {
        return jdbc.query(
                ("SELECT * FROM driver_dispatch_qualification")
                        + (driverId == null ? " ORDER BY driver_code" : " WHERE driver_id = ?"),
                (row, index) -> {
                    List<String> reasons = new ArrayList<>();
                    String status = row.getString("driver_status");
                    if (!"AVAILABLE".equals(status)) reasons.add("Tài xế đang bận hoặc chưa sẵn sàng");
                    String issue = row.getString("qualification_issue");
                    if (issue != null) reasons.add(issue);
                    return new DriverDispatchAssessment(
                            SqlValues.uuid(row, "driver_id"),
                            row.getString("driver_code"),
                            row.getString("full_name"),
                            status,
                            row.getString("employee_code"),
                            row.getString("verification_status"),
                            row.getString("license_class"),
                            row.getString("masked_license"),
                            row.getObject("license_issue_date", LocalDate.class),
                            row.getObject("license_expiry_date", LocalDate.class),
                            row.getBoolean("health_check_passed"),
                            row.getBoolean("safety_training_certified"),
                            row.getObject("hos_continuous_min", Integer.class),
                            row.getObject("hos_daily_min", Integer.class),
                            reasons.isEmpty(),
                            issue,
                            List.copyOf(reasons));
                },
                parameters);
    }
}
