package com.ccadro.asset.validation;

import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.asset.dto.request.QualityReviewHandlingRequest;
import com.ccadro.asset.dto.response.QualityReviewResponse;

@Component
public class QualityReviewValidator {
    public record HandlingValues(String action, String resolution) {}

    public void requireActor(String actor) {
        if (actor == null || actor.isBlank())
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Thiếu người xử lý đã xác thực");
    }

    public void validateFilter(String status) {
        if (status != null && !Set.of("OPEN", "IN_PROGRESS", "RESOLVED").contains(status))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Trạng thái đánh giá không hợp lệ");
    }

    public HandlingValues validateHandling(QualityReviewResponse old, QualityReviewHandlingRequest request) {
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
        return new HandlingValues(action, resolution);
    }

    public void requireUpdated(int updated) {
        if (updated != 1)
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Có người khác vừa cập nhật. Tải lại trước khi lưu.");
    }
}
