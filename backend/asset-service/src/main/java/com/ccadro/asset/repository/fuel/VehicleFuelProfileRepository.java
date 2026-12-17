package com.ccadro.asset.repository.fuel;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.ccadro.asset.fuel.VehicleFuelProfile;

public interface VehicleFuelProfileRepository extends JpaRepository<VehicleFuelProfile, UUID> {}
