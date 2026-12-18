package com.ccadro.asset.repository.custom;

import java.sql.Timestamp;
import java.util.List;

import com.ccadro.asset.dto.response.QualityReviewResponse;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;

/** Persistence operations for this feature. Transaction boundaries belong to the calling service. */
public interface QualityReviewRepositoryCustom {
    PageResult<QualityReviewResponse> list(PageInput input, String status);

    int updateDriverReview(
            String status,
            String action,
            String resolution,
            String actor,
            Timestamp handledAt,
            String id,
            Long version);

    int insertQualityReviewActions(
            String id,
            String reviewId,
            String handlingStatus,
            String status,
            String action,
            String resolution,
            String actor,
            Timestamp createdAt);

    List<QualityReviewResponse> findReviewById(String id);
}
