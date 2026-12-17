package com.ccadro.asset.service;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.ccadro.asset.dto.request.QualityReviewHandlingRequest;
import com.ccadro.asset.dto.response.QualityReviewResponse;
import com.ccadro.asset.repository.custom.QualityReviewRepositoryCustom;
import com.ccadro.asset.validation.QualityReviewValidator;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class QualityReviewService {
    private final QualityReviewRepositoryCustom queries;
    private final QualityReviewValidator validator;

    @Transactional(readOnly = true)
    public PageResult<QualityReviewResponse> list(PageInput input, String status) {
        validator.validateFilter(status);
        return queries.list(input, status);
    }

    @Transactional
    public QualityReviewResponse handle(UUID id, QualityReviewHandlingRequest request, String actor) {
        validator.requireActor(actor);
        QualityReviewResponse old = find(id);
        var values = validator.validateHandling(old, request);
        String action = values.action();
        String resolution = values.resolution();
        Instant now = Instant.now();
        int updated = queries.updateDriverReview(
                request.status(), action, resolution, actor, Timestamp.from(now), id.toString(), request.version());
        validator.requireUpdated(updated);
        queries.insertQualityReviewActions(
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
        return queries.findReviewById(id.toString()).stream()
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy đánh giá"));
    }
}
