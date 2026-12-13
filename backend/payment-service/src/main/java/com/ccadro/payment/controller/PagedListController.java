package com.ccadro.payment.controller;

import static com.ccadro.pagination.JpaPages.filters;

import com.ccadro.pagination.*;
import com.ccadro.payment.dto.response.*;
import com.ccadro.payment.entity.*;
import com.ccadro.payment.mapper.*;
import com.ccadro.payment.service.FinancialActorAccess;
import jakarta.persistence.EntityManager;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@org.springframework.context.annotation.Import(com.ccadro.pagination.PageRequestAdvice.class)
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Transactional(
    readOnly = true,
    isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
public class PagedListController {
  private final EntityManager em;
  private final JdbcTemplate jdbc;
  private final com.ccadro.payment.repository.B2bContractRepository contractRepository;
  private final FinancialActorAccess access;
  private final PaymentMapper payments;
  private final ContractMapper contracts;

  @GetMapping("/payments/page")
  public PageEnvelope<PageResult<PaymentTransactionResponse>> payments(
      @ModelAttribute PageInput input,
      @RequestParam(required = false) String customerId,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String shipmentCode,
      @RequestHeader("X-Auth-Username") String actor,
      @RequestHeader("X-Auth-Scope") String scope) {
    customerId = access.effectiveCustomer(customerId, actor, scope);
    if (customerId != null && customerId.isBlank()) customerId = null;
    input.validate();
    // Constrain the observed substring-search scan only. Exact shipment/status filters
    // must remain free to use their more selective indexes.
    boolean scopedText =
        customerId != null
            && input.getQ() != null
            && !input.getQ().isBlank()
            && (shipmentCode == null || shipmentCode.isBlank())
            && (status == null || status.isBlank())
            && !input.isIncludeDeleted()
            && !input.isDeletedOnly();
    var sql =
        new StringBuilder(
            "SELECT p.* FROM payment_transactions p"
                + (scopedText ? " FORCE INDEX (ix_payment_transactions_customer_id_page)" : "")
                + " WHERE 1=1");
    Map<String, Object> values = new HashMap<>();
    if (input.isDeletedOnly()) sql.append(" AND p.is_deleted=true");
    else if (!input.isIncludeDeleted()) sql.append(" AND p.is_deleted=false");
    if (customerId != null) {
      sql.append(" AND p.customer_id=:owner");
      values.put("owner", customerId);
    }
    if (status != null && !status.isBlank()) {
      sql.append(" AND p.payment_status=:status");
      values.put("status", status);
    }
    if (shipmentCode != null && !shipmentCode.isBlank()) {
      sql.append(" AND p.shipment_code=:shipment");
      values.put("shipment", shipmentCode);
    }
    if (input.getQ() != null && !input.getQ().isBlank()) {
      int i = 0;
      for (String token : JpaPages.normalize(input.getQ()).strip().split("\\s+")) {
        String key = "term" + i++;
        sql.append(" AND p.search_document LIKE :" + key + " ESCAPE '!'");
        values.put(key, "%" + JpaPages.escape(token) + "%");
      }
    }
    return PageEnvelope.of(
        NativePages.query(
                em,
                PaymentTransaction.class,
                sql.toString(),
                "p.created_at DESC,p.id DESC",
                values,
                input)
            .map(payments::toResponse));
  }

  @GetMapping("/contracts/page")
  public PageEnvelope<PageResult<B2bContractResponse>> contracts(
      @ModelAttribute PageInput input,
      @RequestParam(required = false) String customerId,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String contractType,
      @RequestParam(required = false) String shipmentCode,
      @RequestHeader("X-Auth-Username") String actor,
      @RequestHeader("X-Auth-Scope") String scope) {
    customerId = access.effectiveCustomer(customerId, actor, scope);
    return PageEnvelope.of(
        JpaPages.query(
                em,
                B2bContract.class,
                input,
                filters(
                    "customerId",
                    customerId,
                    "contractStatus",
                    status,
                    "contractType",
                    contractType,
                    "shipmentCode",
                    shipmentCode))
            .map(contracts::toResponse));
  }

  private <T> List<T> byShipments(
      Class<T> type, String table, List<String> codes, String customer) {
    if (codes == null || codes.isEmpty()) return List.of();
    if (codes.size() > 100)
      throw new ResponseStatusException(
          HttpStatus.BAD_REQUEST, "Tối đa 100 vận đơn mỗi lần tra cứu");
    var query =
        em.createNativeQuery(
                "SELECT latest.* FROM (SELECT t.*,ROW_NUMBER() OVER(PARTITION BY shipment_code"
                    + " ORDER BY created_at DESC,id DESC) AS rn FROM "
                    + table
                    + " t WHERE NOT is_deleted AND shipment_code IN (:codes)"
                    + (customer == null ? "" : " AND customer_id=:customer")
                    + ") latest WHERE rn=1 ORDER BY shipment_code",
                type)
            .setParameter("codes", codes);
    if (customer != null) query.setParameter("customer", customer);
    @SuppressWarnings("unchecked")
    List<T> rows = query.getResultList();
    return rows;
  }

  @GetMapping("/payments/for-shipments")
  public PageEnvelope<List<PaymentTransactionResponse>> shipmentPayments(
      @RequestParam List<String> codes,
      @RequestParam(required = false) String customerId,
      @RequestHeader("X-Auth-Username") String actor,
      @RequestHeader("X-Auth-Scope") String scope) {
    String owner = access.effectiveCustomer(customerId, actor, scope);
    return PageEnvelope.of(
        byShipments(PaymentTransaction.class, "payment_transactions", codes, owner).stream()
            .map(payments::toResponse)
            .toList());
  }

  @GetMapping("/contracts/for-shipments")
  public PageEnvelope<List<B2bContractResponse>> shipmentContracts(
      @RequestParam List<String> codes,
      @RequestParam(required = false) String customerId,
      @RequestHeader("X-Auth-Username") String actor,
      @RequestHeader("X-Auth-Scope") String scope) {
    String owner = access.effectiveCustomer(customerId, actor, scope);
    return PageEnvelope.of(
        byShipments(B2bContract.class, "b2b_contracts", codes, owner).stream()
            .map(contracts::toResponse)
            .toList());
  }

  @GetMapping("/contracts/summary")
  public PageEnvelope<Map<String, Object>> contractSummary(
      @RequestParam(required = false) String customerId,
      @RequestHeader("X-Auth-Username") String actor,
      @RequestHeader("X-Auth-Scope") String scope) {
    String owner = access.effectiveCustomer(customerId, actor, scope);
    var values =
        owner == null ? Map.<String, Object>of() : Map.<String, Object>of("customer", owner);
    String where = " WHERE NOT is_deleted" + (owner == null ? "" : " AND customer_id=:customer");
    var data =
        new NamedParameterJdbcTemplate(jdbc)
            .queryForMap(
                """
SELECT COUNT(*) AS total_count, COUNT(CASE WHEN contract_status = 'SIGNED_ACTIVE' THEN 1
                                      END) AS active_count,
       COUNT(CASE WHEN contract_status = 'DRAFT' THEN 1
             END) AS draft_count, COUNT(CASE WHEN contract_status = 'SETTLED' THEN 1
                                        END) AS settled_count,
       COALESCE(SUM(sla_penalty_deduction_vnd), 0) AS penalty_vnd,
       COALESCE(SUM(CASE WHEN contract_type = 'SPOT_TRIP' THEN final_settlement_vnd
                    END), 0) AS settlement_vnd
FROM b2b_contracts
"""
                    + where,
                values);
    data.put(
        "deleted_count",
        new NamedParameterJdbcTemplate(jdbc)
            .queryForObject(
                "SELECT count(*) FROM b2b_contracts WHERE is_deleted"
                    + (owner == null ? "" : " AND customer_id=:customer"),
                values,
                Long.class));
    return PageEnvelope.of(data);
  }

  @GetMapping("/contracts/partnership")
  public PageEnvelope<B2bContractResponse> partnership(
      @RequestParam(required = false) String customerId,
      @RequestHeader("X-Auth-Username") String actor,
      @RequestHeader("X-Auth-Scope") String scope) {
    String owner = access.effectiveCustomer(customerId, actor, scope);
    return PageEnvelope.of(
        owner == null
            ? null
            : contractRepository
                .findTopByCustomerIdAndContractTypeAndContractStatusOrderByCreatedAtDesc(
                    owner, "MASTER_MSA", "SIGNED_ACTIVE")
                .map(contracts::toResponse)
                .orElse(null));
  }
}
