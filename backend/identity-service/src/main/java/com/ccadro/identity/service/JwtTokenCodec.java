package com.ccadro.identity.service;

import com.ccadro.identity.entity.BusinessRole;
import com.ccadro.identity.entity.Role;
import com.ccadro.identity.entity.User;
import com.ccadro.identity.exception.AppException;
import com.ccadro.identity.exception.ErrorCode;
import com.ccadro.identity.repository.InvalidatedTokenRepository;
import com.ccadro.identity.security.AccessTokenPolicy;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSObject;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.Payload;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.text.ParseException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.StringJoiner;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;

/** Stateless JWT signing, verification, refresh token hashing, and scope encoding helper. */
@Slf4j
final class JwtTokenCodec {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private JwtTokenCodec() {}

    static SignedJWT verifyToken(
            String token,
            boolean isRefresh,
            String signerKey,
            long refreshableDurationSeconds,
            TokenBlacklistRedisService tokenBlacklistRedisService,
            InvalidatedTokenRepository invalidatedTokenRepository)
            throws JOSEException, ParseException {
        if (token == null || token.isBlank()) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }

        JWSVerifier verifier = new MACVerifier(signerKey.getBytes());
        SignedJWT signedJWT = SignedJWT.parse(token);
        JWTClaimsSet claims = signedJWT.getJWTClaimsSet();
        AccessTokenPolicy.validate(signedJWT.getHeader().getAlgorithm(), claims, Instant.now());

        Date expiryTime = isRefresh
                ? new Date(claims.getIssueTime().toInstant()
                        .plus(refreshableDurationSeconds, ChronoUnit.SECONDS)
                        .toEpochMilli())
                : claims.getExpirationTime();

        boolean verified = signedJWT.verify(verifier);
        if (!(verified && expiryTime.after(new Date()))) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }

        String jti = claims.getJWTID();
        String sid = claims.getStringClaim("sid");
        String subject = claims.getSubject();
        Instant issuedAt = claims.getIssueTime() != null ? claims.getIssueTime().toInstant() : null;

        // 1. Check Redis hot blacklist first (O(1)).
        Boolean redisBlacklisted = tokenBlacklistRedisService != null
                ? tokenBlacklistRedisService.isJtiBlacklisted(jti)
                : null;
        if (Boolean.TRUE.equals(redisBlacklisted)) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }

        // 2. Check session revocation and per-user revoked_before on Redis.
        if (tokenBlacklistRedisService != null) {
            if (sid != null && Boolean.TRUE.equals(tokenBlacklistRedisService.isSessionRevoked(sid))) {
                throw new AppException(ErrorCode.UNAUTHENTICATED);
            }
            if (subject != null
                    && issuedAt != null
                    && Boolean.TRUE.equals(tokenBlacklistRedisService.isIssuedBeforeUserRevocation(subject, issuedAt))) {
                throw new AppException(ErrorCode.UNAUTHENTICATED);
            }
        }

        // 3. Fallback / cross-check MySQL invalidated_tokens.
        if (redisBlacklisted == null && invalidatedTokenRepository.existsById(jti)) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }
        if (Boolean.FALSE.equals(redisBlacklisted) && invalidatedTokenRepository.existsById(jti)) {
            if (tokenBlacklistRedisService != null && claims.getExpirationTime() != null) {
                tokenBlacklistRedisService.blacklistJti(jti, claims.getExpirationTime().toInstant(), "DB_WARMED");
            }
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }

        return signedJWT;
    }

    static String generateToken(
            User user,
            String primaryRole,
            String assignedHubCode,
            String assignedShipperCode,
            Date expiryDate,
            String sessionId,
            Set<Role> effectiveRoles,
            String signerKey) {
        JWSHeader header = new JWSHeader(JWSAlgorithm.HS512);

        JWTClaimsSet.Builder claimsBuilder = new JWTClaimsSet.Builder()
                .subject(user.getUsername())
                .issuer("ccadro.com")
                .issueTime(new Date())
                .expirationTime(expiryDate)
                .jwtID(UUID.randomUUID().toString())
                .claim("userId", user.getId() != null ? user.getId().toString() : "")
                .claim("primaryRole", primaryRole)
                .claim("businessRole", Optional.ofNullable(BusinessRole.forProfile(primaryRole)).map(Enum::name).orElse(null))
                .claim("scope", buildScope(effectiveRoles));

        if (sessionId != null && !sessionId.isBlank()) {
            claimsBuilder.claim("sid", sessionId);
        }
        if (assignedHubCode != null && !assignedHubCode.isBlank()) {
            claimsBuilder.claim("assignedHubCode", assignedHubCode);
        }
        if (assignedShipperCode != null && !assignedShipperCode.isBlank()) {
            claimsBuilder.claim("assignedShipperCode", assignedShipperCode);
        }

        Payload payload = new Payload(claimsBuilder.build().toJSONObject());
        JWSObject jwsObject = new JWSObject(header, payload);

        try {
            jwsObject.sign(new MACSigner(signerKey.getBytes()));
            return jwsObject.serialize();
        } catch (JOSEException ex) {
            log.error("Cannot create token", ex);
            throw new AppException(ErrorCode.UNCATEGORIZED_EXCEPTION, "Lỗi tạo JWT token");
        }
    }

    static String generateOpaqueRefreshToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return "ccr_" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hashRefreshToken(String rawRefreshToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] encoded = digest.digest(rawRefreshToken.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(encoded.length * 2);
            for (byte b : encoded) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    static String truncateDeviceInfo(String ua) {
        if (ua == null || ua.isBlank()) {
            return "Unknown Client";
        }
        String clean = ua.trim();
        return clean.length() > 250 ? clean.substring(0, 250) : clean;
    }

    static List<String> extractPermissionList(Set<Role> roles) {
        Set<String> perms = new LinkedHashSet<>();
        if (roles != null) {
            roles.forEach(role -> {
                if (role.getPermissions() != null) {
                    role.getPermissions().forEach(p -> perms.add(p.getName()));
                }
            });
        }
        return new ArrayList<>(perms);
    }

    static String buildScope(Set<Role> roles) {
        StringJoiner stringJoiner = new StringJoiner(" ");
        if (roles != null && !roles.isEmpty()) {
            roles.forEach(role -> {
                stringJoiner.add("ROLE_" + role.getName());
                if (role.getPermissions() != null && !role.getPermissions().isEmpty()) {
                    role.getPermissions().forEach(permission -> stringJoiner.add(permission.getName()));
                }
            });
        }
        return stringJoiner.toString();
    }
}
