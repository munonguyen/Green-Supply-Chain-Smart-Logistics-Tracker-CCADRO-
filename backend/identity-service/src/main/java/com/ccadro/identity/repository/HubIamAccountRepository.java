package com.ccadro.identity.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.ccadro.identity.entity.HubIamAccount;

@Repository
public interface HubIamAccountRepository extends JpaRepository<HubIamAccount, UUID> {
    Optional<HubIamAccount> findByUsernameIgnoreCase(String username);

    List<HubIamAccount> findByAssignedHubCodeOrderByAccountCodeAsc(String assignedHubCode);

    List<HubIamAccount> findAllByOrderByAccountCodeAsc();

    boolean existsByUsernameIgnoreCase(String username);

    boolean existsByEmailIgnoreCase(String email);
}
