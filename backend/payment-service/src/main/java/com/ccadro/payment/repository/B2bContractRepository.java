package com.ccadro.payment.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.payment.entity.B2bContract;

@Repository
public interface B2bContractRepository extends JpaRepository<B2bContract, UUID> {

    Optional<B2bContract> findByContractNumber(String contractNumber);

    Optional<B2bContract> findTopByShipmentCodeOrderByCreatedAtDesc(String shipmentCode);

    @org.springframework.data.jpa.repository.Query(
            value =
                    """
          SELECT c.*
          FROM b2b_contracts c
          JOIN contract_review r ON r.contract_number=c.contract_number
          WHERE c.customer_id=:customerId
            AND c.contract_type=:contractType
            AND c.contract_status=:contractStatus
            AND c.is_deleted=FALSE
            AND r.status='APPROVED'
            AND (c.effective_from IS NULL
                 OR c.effective_from<=CURRENT_TIMESTAMP)
            AND (c.effective_to IS NULL
                 OR c.effective_to>CURRENT_TIMESTAMP)
          ORDER BY c.created_at DESC
          LIMIT 1
          """,
            nativeQuery = true)
    Optional<B2bContract> findTopByCustomerIdAndContractTypeAndContractStatusOrderByCreatedAtDesc(
            String customerId, String contractType, String contractStatus);

    @org.springframework.data.jpa.repository.Query(
            value =
                    """
          SELECT c.*
          FROM b2b_contracts c
          JOIN contract_review r ON r.contract_number=c.contract_number
          WHERE c.customer_id=:customerId
            AND c.contract_type=:contractType
            AND c.contract_status=:contractStatus
            AND c.is_deleted=FALSE
            AND r.status='APPROVED'
            AND (c.effective_from IS NULL
                 OR c.effective_from<=CURRENT_TIMESTAMP)
            AND (c.effective_to IS NULL
                 OR c.effective_to>CURRENT_TIMESTAMP)
          ORDER BY c.created_at DESC
          LIMIT 1 FOR UPDATE
          """,
            nativeQuery = true)
    Optional<B2bContract> findActiveForCredit(String customerId, String contractType, String contractStatus);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select c from B2bContract c where c.id=:id")
    Optional<B2bContract> findForCredit(@org.springframework.data.repository.query.Param("id") UUID id);

    List<B2bContract> findAllByOrderByCreatedAtDesc();

    List<B2bContract> findByCustomerIdOrderByCreatedAtDesc(String customerId);

    List<B2bContract> findByCustomerIdAndContractStatusOrderByCreatedAtDesc(String customerId, String contractStatus);
}
