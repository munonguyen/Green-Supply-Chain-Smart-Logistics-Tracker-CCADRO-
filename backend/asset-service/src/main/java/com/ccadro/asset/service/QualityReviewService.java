package com.ccadro.asset.service;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.asset.dto.request.QualityReviewHandlingRequest;
import com.ccadro.asset.dto.response.QualityReviewResponse;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class QualityReviewService {
    private final JdbcTemplate jdbc;
    private static final String SELECT =
            """
        SELECT r.*, d.driver_code, d.full_name AS driver_name
        FROM driver_review r LEFT JOIN driver d ON d.id=r.driver_id
        """;

    @Transactional(readOnly = true)
    public PageResult<QualityReviewResponse> list(PageInput input, String status) {
        input.validate();
        if (status != null && !Set.of("OPEN", "IN_PROGRESS", "RESOLVED").contains(status))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Trạng thái đánh giá không hợp lệ");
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

    @Transactional
    public QualityReviewResponse handle(UUID id, QualityReviewHandlingRequest request, String actor) {
        if (actor == null || actor.isBlank())
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Thiếu người xử lý đã xác thực");
        QualityReviewResponse old = find(id);
        if (request.version() == null || request.version() != old.version())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Đánh giá đã được cập nhật. Tải lại trước khi lưu.");
        boolean allowed =
                old.handlingStatus().equals("OPEN") && request.status().equals("IN_PROGRESS")
                        || old.handlingStatus().equals("IN_PROGRESS")
                                && Set.of("IN_PROGRESS", "RESOLVED").contains(request.status());
        if (!allowed)
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Phải tiếp nhận trước khi giải quyết; đánh giá đã đóng không thể sửa.");
        String action = request.correctiveAction() == null
                ? ""
                : request.correctiveAction().trim();
        String resolution =
                request.resolution() == null ? null : request.resolution().trim();
        if (action.isBlank() || request.status().equals("RESOLVED") && (resolution == null || resolution.isBlank()))
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Cần biện pháp xử lý và kết quả trước khi đóng đánh giá.");
        Instant now = Instant.now();
        int updated = jdbc.update(
                """
            UPDATE driver_review SET handling_status=?, corrective_action=?, resolution=?, handled_by=?, handled_at=?, version=version+1
            WHERE id=? AND version=?
            """,
                request.status(),
                action,
                resolution,
                actor,
                Timestamp.from(now),
                id.toString(),
                request.version());
        if (updated != 1)
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Có người khác vừa cập nhật. Tải lại trước khi lưu.");
        jdbc.update(
                """
            INSERT INTO quality_review_actions(id,review_id,from_status,to_status,corrective_action,resolution,actor,created_at)
            VALUES (?,?,?,?,?,?,?,?)
            """,
                UUID.randomUUID().toString(),
                id.toString(),
                old.handlingStatus(),
                request.status(),
                action,
                resolution,
                actor,
                Timestamp.from(now));
        return find(id);
    }

    private QualityReviewResponse find(UUID id) {
        return jdbc.query(SELECT + " WHERE r.id=?", this::map, id.toString()).stream()
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy đánh giá"));
    }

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
