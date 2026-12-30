-- Deploy before Identity Service. Existing sessions require re-authentication after this upgrade.
ALTER TABLE user_sessions ADD COLUMN rotation_history_ready BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE user_sessions ALTER COLUMN rotation_history_ready SET DEFAULT TRUE;
CREATE TABLE refresh_token_history(
 token_hash VARCHAR(128) NOT NULL PRIMARY KEY,
 session_id CHAR(36) NOT NULL,
 consumed_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
 CONSTRAINT fk_refresh_history_session FOREIGN KEY(session_id) REFERENCES user_sessions(id) ON DELETE CASCADE,
 INDEX ix_refresh_history_session(session_id)
) ENGINE=InnoDB;
