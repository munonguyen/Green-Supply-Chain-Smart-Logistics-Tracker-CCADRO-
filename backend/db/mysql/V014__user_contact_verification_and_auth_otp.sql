-- Contact verification columns on users for Email (Brevo) & SMS (eSMS/SpeedSMS) OTP flows.
-- OTP challenges are ephemeral and intentionally NOT stored in SQL (no auth_otp_challenges table, no OTP blacklist).
-- They live exclusively in Redis with TTL (300s), HMAC-SHA256 hashing, rate limiting, and atomic Lua delete-on-use.
ALTER TABLE `users`
  ADD COLUMN `email_verified` BOOLEAN NOT NULL DEFAULT false,
  ADD COLUMN `email_verified_at` DATETIME(6) NULL,
  ADD COLUMN `phone_verified` BOOLEAN NOT NULL DEFAULT false,
  ADD COLUMN `phone_verified_at` DATETIME(6) NULL;
