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
    return PageEnvelope.of(
        JpaPages.query(
                em,
                PaymentTransaction.class,
                input,
                filters(
                    "customerId",
                    customerId,
                    "paymentStatus",
                    status,
                    "shipmentCode",
                    shipmentCode))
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
    String sql;
    if ("payment_transactions".equals(table)) {
      sql = customer == null
          ? "SELECT latest.* FROM (SELECT t.*,ROW_NUMBER() OVER(PARTITION BY shipment_code ORDER BY created_at DESC,id DESC) AS rn FROM payment_transactions t WHERE NOT is_deleted AND shipment_code IN (:codes)) latest WHERE rn=1 ORDER BY shipment_code"
          : "SELECT latest.* FROM (SELECT t.*,ROW_NUMBER() OVER(PARTITION BY shipment_code ORDER BY created_at DESC,id DESC) AS rn FROM payment_transactions t WHERE NOT is_deleted AND shipment_code IN (:codes) AND customer_id=:customer) latest WHERE rn=1 ORDER BY shipment_code";
    } else if ("b2b_contracts".equals(table)) {
      sql = customer == null
          ? "SELECT latest.* FROM (SELECT t.*,ROW_NUMBER() OVER(PARTITION BY shipment_code ORDER BY created_at DESC,id DESC) AS rn FROM b2b_contracts t WHERE NOT is_deleted AND shipment_code IN (:codes)) latest WHERE rn=1 ORDER BY shipment_code"
          : "SELECT latest.* FROM (SELECT t.*,ROW_NUMBER() OVER(PARTITION BY shipment_code ORDER BY created_at DESC,id DESC) AS rn FROM b2b_contracts t WHERE NOT is_deleted AND shipment_code IN (:codes) AND customer_id=:customer) latest WHERE rn=1 ORDER BY shipment_code";
    } else {
      throw new IllegalArgumentException("Unsupported table: " + table);
    }
    var query = em.createNativeQuery(sql, type).setParameter("codes", codes);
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
    var named = new NamedParameterJdbcTemplate(jdbc);
    var data =
        named.queryForMap(
            owner == null
                ? """
                  SELECT COUNT(*) AS total_count,
                         COUNT(CASE WHEN contract_status = 'SIGNED_ACTIVE' THEN 1 END) AS active_count,
                         COUNT(CASE WHEN contract_status = 'DRAFT' THEN 1 END) AS draft_count,
                         COUNT(CASE WHEN contract_status = 'SETTLED' THEN 1 END) AS settled_count,
                         COALESCE(SUM(sla_penalty_deduction_vnd), 0) AS penalty_vnd,
                         COALESCE(SUM(CASE WHEN contract_type = 'SPOT_TRIP' THEN final_settlement_vnd END), 0) AS settlement_vnd
                  FROM b2b_contracts
                  WHERE NOT is_deleted
                  """
                : """
                  SELECT COUNT(*) AS total_count,
                         COUNT(CASE WHEN contract_status = 'SIGNED_ACTIVE' THEN 1 END) AS active_count,
                         COUNT(CASE WHEN contract_status = 'DRAFT' THEN 1 END) AS draft_count,
                         COUNT(CASE WHEN contract_status = 'SETTLED' THEN 1 END) AS settled_count,
                         COALESCE(SUM(sla_penalty_deduction_vnd), 0) AS penalty_vnd,
                         COALESCE(SUM(CASE WHEN contract_type = 'SPOT_TRIP' THEN final_settlement_vnd END), 0) AS settlement_vnd
                  FROM b2b_contracts
                  WHERE NOT is_deleted AND customer_id=:customer
                  """,
            values);
    data.put(
        "deleted_count",
        named.queryForObject(
            owner == null
                ? "SELECT count(*) FROM b2b_contracts WHERE is_deleted"
                : "SELECT count(*) FROM b2b_contracts WHERE is_deleted AND customer_id=:customer",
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
