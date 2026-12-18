package com.ccadro.asset.validation;

import java.util.Objects;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.asset.dto.request.DriverReviewRequest;
import com.ccadro.asset.entity.DriverReview;

@Component
public class DriverFeedbackValidator {
    public void validate(DriverReviewRequest request) {
        if (request.getTripId() == null
                || request.getRating() == null
                || request.getRating() < 1
                || request.getRating() > 5)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chọn chuyến đã giao hợp lệ và điểm từ 1 đến 5.");
    }

    public void requireMatchingShipment(DriverReviewRequest request, String shipmentCode) {
        if (request.getShipmentCode() != null && !request.getShipmentCode().equals(shipmentCode))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Mã vận đơn không khớp chuyến giao.");
    }

    public void requireSameReview(DriverReview old, DriverReviewRequest request) {
        if (!Objects.equals(old.getRating(), request.getRating())
                || !Objects.equals(old.getComment(), text(request.getComment()))
                || !Objects.equals(old.getAuthorName(), author(request.getAuthorName())))
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Chuyến này đã được đánh giá; không thể gửi lại nội dung khác.");
    }

    public String text(String value) {
        return value == null ? null : value.trim();
    }

    public String author(String value) {
        return value == null || value.isBlank() ? "Khách hàng Doanh nghiệp B2B" : value.trim();
    }
}
