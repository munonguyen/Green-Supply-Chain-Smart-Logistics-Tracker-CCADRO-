package com.ccadro.asset.repository.custom;

import java.util.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.ccadro.asset.dto.response.ReviewableTripResponse;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class DriverFeedbackRepositoryCustomImpl implements DriverFeedbackRepositoryCustom {
    private final JdbcTemplate jdbc;
    private static final String ELIGIBLE =
            """
        SELECT t.id, s.shipment_code FROM trip t JOIN shipment s ON s.id=t.shipment_id
        JOIN users u ON u.customer_id=s.customer_id
        WHERE t.driver_id=? AND u.username=? AND NOT u.is_deleted AND u.status='ACTIVE'
        AND NOT t.is_deleted AND NOT s.is_deleted
        AND t.status IN ('DELIVERED','COMPLETED') AND s.status IN ('DELIVERED','COMPLETED')
        """;

    @Override
    public Optional<ReviewableTripResponse> eligibleTrip(UUID driverId, UUID tripId, String username) {
        return jdbc
                .query(
                        ELIGIBLE + " AND t.id=?",
                        (rs, n) -> new ReviewableTripResponse(UUID.fromString(rs.getString(1)), rs.getString(2)),
                        driverId.toString(),
                        username,
                        tripId.toString())
                .stream()
                .findFirst();
    }

    @Override
    public List<ReviewableTripResponse> reviewableTrips(UUID driverId, String username) {
        return jdbc.query(
                ELIGIBLE
                        + """
            AND NOT EXISTS (SELECT 1 FROM driver_review r WHERE r.trip_id=t.id AND r.submitted_by=u.username)
            ORDER BY t.created_at DESC,t.id DESC LIMIT 100
            """,
                (rs, n) -> new ReviewableTripResponse(UUID.fromString(rs.getString(1)), rs.getString(2)),
                driverId.toString(),
                username);
    }
}
