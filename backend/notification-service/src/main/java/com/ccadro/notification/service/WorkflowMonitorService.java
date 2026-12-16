package com.ccadro.notification.service;

import java.time.Instant;
import java.util.*;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;

/** Read-only operational checks. Provider configuration and manual review are not certification. */
@Service
@RequiredArgsConstructor
public class WorkflowMonitorService {
    private final JdbcTemplate jdbc;
    private final BusinessEmailService emails;

    @Value("${ccadro.workflow.review-alert-hours:24}")
    private int reviewHours;

    @Value("${ccadro.workflow.delivery-alert-seconds:300}")
    private int deliverySeconds;

    // Preserve counts for the whole dataset even when only the first 100 findings are displayed.
    private static final String FINDINGS =
            """
WITH thresholds AS (SELECT now()-INTERVAL ? HOUR AS review_before,
                            now()-INTERVAL ? SECOND AS delivery_before),
findings AS (
  SELECT 'COMPANY_REVIEW' AS category, CAST(id AS CHAR) AS reference, status,
    CASE WHEN status='PENDING_REVIEW' AND submitted_at<t.review_before THEN 'WARNING' ELSE 'WAITING' END AS severity,
    CASE WHEN status='REJECTED' THEN 'Khách hàng bổ sung hồ sơ đăng ký doanh nghiệp'
      ELSE 'Quản trị viên đối chiếu đăng ký, thẩm quyền và liên hệ doanh nghiệp' END AS next_action,
    submitted_at AS observed_at
  FROM company_applications CROSS JOIN thresholds t WHERE status IN ('PENDING_REVIEW','REJECTED')
  UNION ALL
  SELECT CASE WHEN c.contract_type='MASTER_MSA' THEN 'COOPERATION_CONTRACT' ELSE 'TRIP_CONTRACT' END,
    c.contract_number, COALESCE(r.status,'NOT_ISSUED'),
    CASE WHEN c.contract_status='SIGNED_ACTIVE' OR (r.status='PENDING_REVIEW' AND r.submitted_at<t.review_before) THEN 'WARNING' ELSE 'WAITING' END,
    CASE WHEN r.status='PENDING_REVIEW' THEN 'Người thẩm định độc lập kiểm tra chữ ký và nội dung bản gửi lại'
      WHEN r.status='REJECTED' THEN 'Khách hàng gửi lại hợp đồng có chữ ký theo yêu cầu'
      WHEN r.status='INVITED' THEN 'Theo dõi email phát hành và chờ khách hàng trả bản có chữ ký'
      ELSE 'Phát hành hợp đồng qua email sau khi đủ điều kiện' END,
    COALESCE(r.submitted_at,c.created_at)
  FROM b2b_contracts c LEFT JOIN contract_review r USING(contract_number) CROSS JOIN thresholds t
  WHERE NOT c.is_deleted AND c.contract_status IN ('DRAFT','SIGNED_ACTIVE') AND COALESCE(r.status,'')<>'APPROVED'
  UNION ALL
  SELECT 'CONTRACT_REVIEW_INTEGRITY',r.contract_number,r.status,'CRITICAL',
    'Kiểm tra bằng chứng phê duyệt và tính độc lập của người thẩm định',r.reviewed_at
  FROM contract_review r JOIN b2b_contracts c USING(contract_number)
  WHERE NOT c.is_deleted AND r.status='APPROVED' AND (r.signed_pdf IS NULL
    OR r.reviewed_by IS NULL OR r.reviewed_by=r.invited_by OR r.reviewed_by=r.submitted_by
    OR NULLIF(trim(r.review_evidence),'') IS NULL)
  UNION ALL
  SELECT 'COOPERATION_EXPIRED', c.contract_number,c.contract_status,'WARNING',
    'Gia hạn hợp đồng hợp tác trước khi phát hành hợp đồng chuyến mới',c.effective_to
  FROM b2b_contracts c WHERE NOT c.is_deleted AND c.contract_type='MASTER_MSA'
    AND c.contract_status='SIGNED_ACTIVE' AND c.effective_to<now()
  UNION ALL
  SELECT 'PAYOS_AMOUNT_MISMATCH',p.transaction_code,p.payment_status,'CRITICAL',
    'Đối soát lệnh PayOS và hóa đơn, chưa xác nhận thu tiền',o.created_at
  FROM payos_orders o JOIN payment_transactions p USING(transaction_code)
  WHERE o.amount_vnd<>p.total_amount_vnd
  UNION ALL
  SELECT 'PAYOS_RECONCILIATION',p.transaction_code,o.reconciliation_status,
    CASE WHEN o.provider_state='PAID' AND p.payment_status NOT IN ('PAID','REFUNDED') THEN 'CRITICAL' ELSE 'WARNING' END,
    'Kiểm tra lệnh PayOS hiện có và bằng chứng ngân hàng; không tạo khoản thu hoặc hoàn thay thế',
    COALESCE(o.last_checked_at,o.created_at)
  FROM payos_orders o JOIN payment_transactions p USING(transaction_code) CROSS JOIN thresholds t
  WHERE o.reconciliation_status='REVIEW_REQUIRED'
     OR (o.last_checked_at IS NULL AND o.created_at<t.delivery_before)
     OR o.next_check_at<t.delivery_before
  UNION ALL
  SELECT 'PAID_CLOSED_SHIPMENT',p.transaction_code,p.payment_status,'CRITICAL',
    'Tiền đã nhận cho vận đơn đã đóng: kiểm tra hồ sơ và ghi nhận hoàn tiền có chứng từ; không mở lại vận chuyển',p.paid_at
  FROM payment_transactions p LEFT JOIN shipment s ON s.shipment_code=p.shipment_code AND s.customer_id=p.customer_id
  WHERE p.payment_status='PAID' AND (s.id IS NULL OR s.status='CANCELLED' OR (s.is_deleted AND s.status<>'COMPLETED'))
  UNION ALL
  SELECT 'PAID_MISSING_EVIDENCE',p.transaction_code,p.payment_status,'CRITICAL',
    'Kiểm tra giao dịch đã thu và khôi phục chứng từ có kiểm soát',p.created_at
  FROM payment_transactions p LEFT JOIN payment_evidence e USING(transaction_code)
  WHERE p.payment_status='PAID' AND e.id IS NULL
  UNION ALL
  SELECT 'BUSINESS_EMAIL',i.aggregate_reference,i.status,
    CASE WHEN i.status IN ('FAILED','REVIEW_REQUIRED') THEN 'WARNING' ELSE 'WAITING' END,
    CASE WHEN i.status='REVIEW_REQUIRED' THEN 'Đối soát nhà cung cấp trước khi quyết định gửi lại'
      ELSE 'Kiểm tra hàng đợi và cấu hình gửi email' END,i.created_at
  FROM business_email_inbox i CROSS JOIN thresholds t
  WHERE i.status IN ('FAILED','REVIEW_REQUIRED') OR (i.status IN ('PENDING','PROCESSING') AND i.created_at<t.delivery_before)
  UNION ALL
  SELECT 'BUSINESS_EVENT',o.aggregate_reference,o.status,'WARNING',
    'Kiểm tra phát Kafka và consumer nhận email nghiệp vụ',o.created_at
  FROM business_email_outbox o LEFT JOIN business_email_inbox i USING(id) CROSS JOIN thresholds t
  WHERE i.id IS NULL AND o.created_at<t.delivery_before
  UNION ALL
  SELECT 'CONTRACT_EMAIL',o.contract_number,COALESCE(i.status,o.status),'WARNING',
    'Kiểm tra Kafka, email hợp đồng và đối soát nhà cung cấp nếu kết quả chưa rõ',o.created_at
  FROM contract_mail_outbox o LEFT JOIN contract_mail_inbox i USING(id) CROSS JOIN thresholds t
  WHERE COALESCE(i.status,o.status)<>'SENT' AND o.created_at<t.delivery_before
  UNION ALL
  SELECT 'PAYMENT_RECEIPT',e.transaction_code,COALESCE(i.status,e.delivery_status),'WARNING',
    'Kiểm tra Kafka và email biên nhận, đối soát nhà cung cấp trước khi gửi lại',e.created_at
  FROM payment_evidence e LEFT JOIN payment_email_inbox i ON i.event_id=e.id CROSS JOIN thresholds t
  WHERE COALESCE(i.status,e.delivery_status) NOT IN ('PROVIDER_ACCEPTED','DELIVERED') AND e.created_at<t.delivery_before
)
""";

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Map<String, Object> snapshot(String scope) {
        return snapshot(scope, true);
    }

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Map<String, Object> snapshot(String scope, boolean includeFindings) {
        if (scope == null || Arrays.stream(scope.split("\\s+")).noneMatch("ROLE_ADMIN"::equals))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Chỉ quản trị viên được xem giám sát nghiệp vụ");
        var findings = includeFindings
                ? jdbc.queryForList(
                        FINDINGS
                                + " SELECT * FROM findings ORDER BY CASE severity WHEN 'CRITICAL' THEN 0 WHEN"
                                + " 'WARNING' THEN 1 ELSE 2 END,observed_at LIMIT 100",
                        reviewHours,
                        deliverySeconds)
                : List.of();
        var counts = jdbc.queryForList(
                FINDINGS + " SELECT severity,count(*) AS count FROM findings GROUP BY severity",
                reviewHours,
                deliverySeconds);
        var stages = jdbc.queryForList(
                """
SELECT 'COMPANY_REGISTRATION' AS stage,status,count(*) AS count FROM company_applications GROUP BY status
UNION ALL SELECT contract_type,contract_status,count(*) FROM b2b_contracts WHERE NOT is_deleted GROUP BY contract_type,contract_status
UNION ALL SELECT 'PAYMENT',payment_status,count(*) FROM payment_transactions WHERE NOT is_deleted GROUP BY payment_status
UNION ALL SELECT 'RECEIPT',delivery_status,count(*) FROM payment_evidence GROUP BY delivery_status
""");
        return Map.of(
                "observedAt",
                Instant.now(),
                "findings",
                findings,
                "counts",
                counts,
                "stages",
                stages,
                "detailLimit",
                100,
                "reviewAlertHours",
                reviewHours,
                "deliveryAlertSeconds",
                deliverySeconds,
                "emailConfigured",
                emails.deliveryConfigured(),
                "signatureVerification",
                "MANUAL_INDEPENDENT_REVIEW");
    }

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public com.ccadro.pagination.PageResult<Map<String, Object>> findings(
            String scope, com.ccadro.pagination.PageInput input, String severity) {
        if (scope == null || Arrays.stream(scope.split("\\s+")).noneMatch("ROLE_ADMIN"::equals))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        String sql = FINDINGS.replace("INTERVAL ? HOUR", "INTERVAL :review HOUR")
                        .replace("INTERVAL ? SECOND", "INTERVAL :delivery SECOND")
                + " SELECT * FROM findings WHERE (:severity='' OR severity=:severity)";
        return com.ccadro.pagination.JdbcPages.query(
                jdbc,
                sql,
                "CASE severity WHEN 'CRITICAL' THEN 0 WHEN 'WARNING' THEN 1 ELSE 2 END,(observed_at IS NULL),observed_at,category,reference",
                Map.of("review", reviewHours, "delivery", deliverySeconds, "severity", Objects.toString(severity, "")),
                input);
    }
}
