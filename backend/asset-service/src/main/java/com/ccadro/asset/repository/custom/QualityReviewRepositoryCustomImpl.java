package com.ccadro.asset.repository.custom;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.ccadro.asset.dto.response.QualityReviewResponse;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class QualityReviewRepositoryCustomImpl implements QualityReviewRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public PageResult<QualityReviewResponse> list(PageInput input, String status) {
        input.validate();
        String where = " WHERE 1=1";
        List<Object> args = new ArrayList<>();
        if (status != null) {
            where += " AND r.handling_status=?";
            args.add(status);
        }
        if (input.getQ() != null && !input.getQ().isBlank()) {
            // Treat SQL wildcard characters as literal input.
            String q = "%"
                    + input.getQ().trim().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
            where +=
                    " AND (r.author_name LIKE ? ESCAPE '!' OR r.shipment_code LIKE ? ESCAPE '!' OR d.driver_code LIKE ? ESCAPE '!')";
            args.addAll(List.of(q, q, q));
        }
        List<Object> bounded = new ArrayList<>(args);
        bounded.add(input.getSize() + 1);
        bounded.add(input.offset());
        List<QualityReviewResponse> rows = jdbc.query(
                SELECT + where + " ORDER BY r.created_at DESC, r.id DESC LIMIT ? OFFSET ?",
                this::map,
                bounded.toArray());
        if (!input.isIncludeTotal()) return PageResult.slice(rows, input);
        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM driver_review r LEFT JOIN driver d ON d.id=r.driver_id" + where,
                Long.class,
                args.toArray());
        return PageResult.of(rows.subList(0, Math.min(rows.size(), input.getSize())), input, total == null ? 0 : total);
    }

    @Override
    public int updateDriverReview(
            String status,
            String action,
            String resolution,
            String actor,
            Timestamp handledAt,
            String id,
            Long version) {
        return jdbc.update(
                """
            UPDATE driver_review SET handling_status=?, corrective_action=?, resolution=?, handled_by=?, handled_at=?, version=version+1
            WHERE id=? AND version=?
            """,
                status,
                action,
                resolution,
                actor,
                handledAt,
                id,
                version);
    }

    @Override
    public int insertQualityReviewActions(
            String id,
            String reviewId,
            String handlingStatus,
            String status,
            String action,
            String resolution,
            String actor,
            Timestamp createdAt) {
        return jdbc.update(
                """
            INSERT INTO quality_review_actions(id,review_id,from_status,to_status,corrective_action,resolution,actor,created_at)
            VALUES (?,?,?,?,?,?,?,?)
            """,
                id,
                reviewId,
                handlingStatus,
                status,
                action,
                resolution,
                actor,
                createdAt);
    }

    @Override
    public List<QualityReviewResponse> findReviewById(String id) {
        return jdbc.query(SELECT + " WHERE r.id=?", this::map, id);
    }

    private static final String SELECT =
            """
        SELECT r.*, d.driver_code, d.full_name AS driver_name
        FROM driver_review r LEFT JOIN driver d ON d.id=r.driver_id
        """;

    private QualityReviewResponse map(ResultSet rs, int row) throws SQLException {
        Timestamp handled = rs.getTimestamp("handled_at");
        return new QualityReviewResponse(
                UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("driver_id")),
                rs.getString("driver_code"),
                rs.getString("driver_name"),
                rs.getString("author_name"),
                rs.getString("shipment_code"),
                rs.getInt("rating"),
                rs.getString("comment"),
                rs.getTimestamp("created_at").toInstant(),
                rs.getString("handling_status"),
                rs.getString("corrective_action"),
                rs.getString("resolution"),
                rs.getString("handled_by"),
                handled == null ? null : handled.toInstant(),
                rs.getLong("version"));
    }
}
