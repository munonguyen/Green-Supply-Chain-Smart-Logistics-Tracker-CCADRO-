package com.ccadro.asset.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.asset.entity.DriverReview;

@Repository
public interface DriverReviewRepository extends JpaRepository<DriverReview, UUID> {
    java.util.Optional<DriverReview> findByTripIdAndSubmittedBy(UUID tripId, String submittedBy);

    List<DriverReview> findByDriverIdOrderByCreatedAtDesc(UUID driverId);

    @org.springframework.data.jpa.repository.Query(
            "select avg(r.rating) from DriverReview r where r.driverId = :driverId")
    Double averageRating(@org.springframework.data.repository.query.Param("driverId") UUID driverId);
}
