package com.ccadro.payment.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.payment.entity.ContractSlaEvent;

@Repository
public interface ContractSlaEventRepository extends JpaRepository<ContractSlaEvent, UUID> {

    List<ContractSlaEvent> findByContractNumberOrderByCreatedAtDesc(String contractNumber);
}
