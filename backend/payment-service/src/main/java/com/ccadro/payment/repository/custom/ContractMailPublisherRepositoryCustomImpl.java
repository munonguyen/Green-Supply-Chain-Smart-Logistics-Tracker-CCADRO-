package com.ccadro.payment.repository.custom;

import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class ContractMailPublisherRepositoryCustomImpl implements ContractMailPublisherRepositoryCustom {
    private final JdbcTemplate jdbc;

    @Override
    public Map<String, Object> findContractReview(Object contractNumber) {
        return jdbc.queryForMap(
                "SELECT r.issued_pdf,c.contract_type FROM contract_review r JOIN b2b_contracts c"
                        + " USING(contract_number) WHERE r.contract_number=?",
                contractNumber);
    }
}
