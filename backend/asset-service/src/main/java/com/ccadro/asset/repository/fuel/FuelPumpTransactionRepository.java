package com.ccadro.asset.repository.fuel;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ccadro.asset.fuel.FuelPumpTransaction;

public interface FuelPumpTransactionRepository extends JpaRepository<FuelPumpTransaction, UUID> {
    Optional<FuelPumpTransaction> findByTransactionRef(String transactionRef);

    List<FuelPumpTransaction> findTop100ByOrderByPumpedAtDesc();

    Optional<FuelPumpTransaction> findFirstByAssetKindAndAssetCodeAndValidationStatusOrderByPumpedAtDesc(
            String assetKind, String assetCode, String validationStatus);
}
