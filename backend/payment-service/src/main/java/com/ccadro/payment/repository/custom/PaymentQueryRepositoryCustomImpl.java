package com.ccadro.payment.repository.custom;

import static com.ccadro.pagination.JpaPages.filters;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jakarta.persistence.EntityManager;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.ccadro.pagination.JpaPages;
import com.ccadro.pagination.NativePages;
import com.ccadro.pagination.PageInput;
import com.ccadro.pagination.PageResult;
import com.ccadro.payment.entity.B2bContract;
import com.ccadro.payment.entity.PaymentTransaction;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class PaymentQueryRepositoryCustomImpl implements PaymentQueryRepositoryCustom {
    private final EntityManager em;
    private final JdbcTemplate jdbc;

    @Override
    public PageResult<PaymentTransaction> payments(
            PageInput input, String customerId, String status, String shipmentCode) {
        input.validate();
        // Constrain the observed substring-search scan only. Exact shipment/status filters
        // must remain free to use their more selective indexes.
        boolean scopedText = customerId != null
                && input.getQ() != null
                && !input.getQ().isBlank()
                && (shipmentCode == null || shipmentCode.isBlank())
                && (status == null || status.isBlank())
                && !input.isIncludeDeleted()
                && !input.isDeletedOnly();
        var sql = new StringBuilder("SELECT p.* FROM payment_transactions p"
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
        return NativePages.query(
                em, PaymentTransaction.class, sql.toString(), "p.created_at DESC,p.id DESC", values, input);
    }

    @Override
    public Map<String, Object> contractSummary(String owner) {
        var values = owner == null ? Map.<String, Object>of() : Map.<String, Object>of("customer", owner);
        String where = " WHERE NOT is_deleted" + (owner == null ? "" : " AND customer_id=:customer");
        var data = new NamedParameterJdbcTemplate(jdbc)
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
        return data;
    }

    private <T> List<T> byShipments(Class<T> type, String table, List<String> codes, String customer) {
        if (codes == null || codes.isEmpty()) return List.of();
        var query = em.createNativeQuery(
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

    @Override
    public PageResult<B2bContract> findContracts(
            PageInput input, String customerId, String status, String contractType, String shipmentCode) {
        return JpaPages.query(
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
                        shipmentCode));
    }

    @Override
    public List<PaymentTransaction> findLatestPaymentsByShipments(List<String> codes, String customer) {
        return byShipments(PaymentTransaction.class, "payment_transactions", codes, customer);
    }

    @Override
    public List<B2bContract> findLatestContractsByShipments(List<String> codes, String customer) {
        return byShipments(B2bContract.class, "b2b_contracts", codes, customer);
    }
}
