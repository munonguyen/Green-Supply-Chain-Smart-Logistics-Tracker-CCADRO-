package com.ccadro.identity.repository;

import com.ccadro.identity.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<User, UUID> {
    @org.springframework.data.jpa.repository.Query(value="SELECT company_id,count(*) FROM users WHERE is_deleted=false AND company_id IS NOT NULL GROUP BY company_id",nativeQuery=true)
    java.util.List<Object[]> countActiveByCompany();
    Optional<User> findByUsername(String username);
    Optional<User> findByEmailIgnoreCase(String email);
    Optional<User> findFirstByPhoneNumber(String phoneNumber);
    Optional<User> findByUsernameIgnoreCaseOrEmailIgnoreCase(String username, String email);
    boolean existsByUsername(String username);
    boolean existsByEmail(String email);
}
