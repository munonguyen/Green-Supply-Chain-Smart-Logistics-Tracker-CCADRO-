package com.ccadro.identity.service;

/**
 * Immutable context returned when a single-use OTP verification token is atomically consumed from Redis.
 */
public record VerifiedOtpContext(String channel, String target, String purpose, String username) {}
