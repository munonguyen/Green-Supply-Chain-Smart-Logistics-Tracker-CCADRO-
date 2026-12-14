package com.ccadro.identity.repository;

import com.ccadro.identity.entity.JobApplication;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface JobApplicationRepository extends JpaRepository<JobApplication, UUID> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select a from JobApplication a where a.id = :id")
    Optional<JobApplication> findForReview(@org.springframework.data.repository.query.Param("id") UUID id);

    Optional<JobApplication> findByApplicationCodeIgnoreCase(String applicationCode);

    List<JobApplication> findByEmailIgnoreCase(String email);

    List<JobApplication> findByNationalId(String nationalId);

    boolean existsByApplicationCodeIgnoreCase(String applicationCode);
}

