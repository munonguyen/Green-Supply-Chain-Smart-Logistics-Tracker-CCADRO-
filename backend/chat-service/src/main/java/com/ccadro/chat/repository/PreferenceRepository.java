package com.ccadro.chat.repository;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.ccadro.chat.entity.Preference;

@Repository
public class PreferenceRepository {
    private final JdbcTemplate db;

    public PreferenceRepository(JdbcTemplate db) {
        this.db = db;
    }

    public List<Preference> findByUsername(String user) {
        return db.query(
                "SELECT * FROM chat_preference WHERE username=? ORDER BY conversation_id LIMIT 200",
                (r, n) -> new Preference(
                        r.getString("id"),
                        r.getString("username"),
                        r.getString("conversation_id"),
                        r.getBoolean("pinned"),
                        r.getBoolean("muted")),
                user);
    }

    public void upsert(String id, String user, String room, Boolean pinned, Boolean muted) {
        db.update(
                "INSERT INTO chat_preference(id,username,conversation_id,pinned,muted) VALUES"
                        + " (?,?,?,COALESCE(?,FALSE),COALESCE(?,FALSE)) ON DUPLICATE KEY UPDATE"
                        + " pinned=COALESCE(?,pinned),muted=COALESCE(?,muted)",
                id,
                user,
                room,
                pinned,
                muted,
                pinned,
                muted);
    }
}
