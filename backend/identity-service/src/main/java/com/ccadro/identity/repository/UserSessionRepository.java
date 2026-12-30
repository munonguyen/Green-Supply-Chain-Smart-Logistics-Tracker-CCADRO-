package com.ccadro.identity.repository;

import com.ccadro.identity.entity.UserSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserSessionRepository extends JpaRepository<UserSession, UUID> {

    @Query(value = """
        SELECT id FROM user_sessions WHERE refresh_token_hash=:hash OR previous_refresh_token_hash=:hash
        UNION SELECT session_id FROM refresh_token_history WHERE token_hash=:hash LIMIT 1
        """, nativeQuery = true)
    Optional<UUID> findSessionIdForRefresh(@org.springframework.data.repository.query.Param("hash") String hash);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from UserSession s where s.id=:id")
    Optional<UserSession> lockForRefresh(@org.springframework.data.repository.query.Param("id") UUID id);

    @Modifying
    @Query(value="INSERT INTO refresh_token_history(token_hash,session_id) VALUES(:hash,:session)",nativeQuery=true)
    void recordConsumedRefresh(@org.springframework.data.repository.query.Param("hash") String hash,
        @org.springframework.data.repository.query.Param("session") UUID session);

    Optional<UserSession> findByRefreshTokenHash(String refreshTokenHash);

    Optional<UserSession> findByPreviousRefreshTokenHash(String previousRefreshTokenHash);

    List<UserSession> findByUsernameIgnoreCaseAndRevokedFalseOrderByLastRefreshedAtDesc(String username);

    List<UserSession> findByFamilyIdAndRevokedFalse(UUID familyId);

    @Modifying
    @Query("DELETE FROM UserSession s WHERE s.expiresAt < :cutoff OR (s.revoked = true AND s.revokedAt < :cutoff)")
    int deleteExpiredOrOldRevokedBefore(Instant cutoff);
}

