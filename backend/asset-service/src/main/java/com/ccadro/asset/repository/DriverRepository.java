package com.ccadro.asset.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.asset.entity.Driver;
import com.ccadro.asset.entity.enums.DriverStatus;

@Repository
public interface DriverRepository extends JpaRepository<Driver, UUID> {
    @org.springframework.data.jpa.repository.Query(
            value = "SELECT * FROM driver WHERE id = :id FOR UPDATE",
            nativeQuery = true)
    Optional<Driver> findForAssignment(@org.springframework.data.repository.query.Param("id") UUID id);

    Optional<Driver> findByAccountUsernameIgnoreCaseAndIsDeletedFalse(String accountUsername);

    @org.springframework.data.jpa.repository.Query(
            value = "SELECT COUNT(*) FROM trip WHERE driver_id=:id AND status IN"
                    + " ('SCHEDULED','EN_ROUTE','DELIVERED','DELAYED','IN_TRANSIT')",
            nativeQuery = true)
    long countOpenTrips(@org.springframework.data.repository.query.Param("id") UUID id);

    Optional<Driver> findByDriverCode(String driverCode);

    Optional<Driver> findByAccountUsernameIgnoreCase(String accountUsername);

    Optional<Driver> findByEmailIgnoreCase(String email);

    Optional<Driver> findByPhone(String phone);

    Optional<Driver> findByFullNameIgnoreCase(String fullName);

    List<Driver> findByStatus(DriverStatus status);

    List<Driver> findByLicenseClassIgnoreCase(String licenseClass);

    List<Driver> findByStatusAndLicenseClassIgnoreCase(DriverStatus status, String licenseClass);
}
