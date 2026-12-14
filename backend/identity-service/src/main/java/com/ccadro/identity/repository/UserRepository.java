package com.ccadro.identity.repository;

import com.ccadro.identity.entity.User;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface UserRepository extends JpaRepository<User, UUID> {
  @org.springframework.data.jpa.repository.Query(
      value =
          "SELECT company_id,count(*) FROM users WHERE is_deleted=false AND company_id IS NOT NULL"
              + " GROUP BY company_id",
      nativeQuery = true)
  java.util.List<Object[]> countActiveByCompany();

  // Introspection reads these grants on every request; fetch them in one query.
  @org.springframework.data.jpa.repository.EntityGraph(
      attributePaths = {"roles", "roles.permissions"})
  Optional<User> findByUsername(String username);

  Optional<User> findByUsernameIgnoreCaseOrEmailIgnoreCase(String username, String email);

  // Login attempts for one account serialize so concurrent failures cannot lose increments.
  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @org.springframework.data.jpa.repository.Query("select u from User u where u.username = :login")
  Optional<User> findForLoginByUsername(@org.springframework.data.repository.query.Param("login") String login);

  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @org.springframework.data.jpa.repository.Query("select u from User u where u.email = :login")
  Optional<User> findForLoginByEmail(@org.springframework.data.repository.query.Param("login") String login);

  boolean existsByUsername(String username);

  boolean existsByEmail(String email);
}
