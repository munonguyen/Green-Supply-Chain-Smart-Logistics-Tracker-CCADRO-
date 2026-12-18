package com.ccadro.identity.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.identity.entity.Company;

@Repository
public interface CompanyRepository extends JpaRepository<Company, UUID> {
    Optional<Company> findByCompanyCodeIgnoreCase(String companyCode);

    Optional<Company> findByTaxCode(String taxCode);

    boolean existsByCompanyCodeIgnoreCase(String companyCode);

    boolean existsByTaxCode(String taxCode);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select c from Company c where c.id=:id")
    Optional<Company> findForUpdate(@org.springframework.data.repository.query.Param("id") UUID id);

    @org.springframework.data.jpa.repository.Query(
            value = "SELECT EXISTS(SELECT 1 FROM users WHERE company_id=:id OR customer_id=:code) +"
                    + " EXISTS(SELECT 1 FROM shipment WHERE customer_id=:code) + EXISTS(SELECT 1 FROM"
                    + " payment_transactions WHERE customer_id=:code) + EXISTS(SELECT 1 FROM"
                    + " b2b_contracts WHERE customer_id=:code)",
            nativeQuery = true)
    long countCustomerReferenceKinds(
            @org.springframework.data.repository.query.Param("id") UUID id,
            @org.springframework.data.repository.query.Param("code") String code);
}
