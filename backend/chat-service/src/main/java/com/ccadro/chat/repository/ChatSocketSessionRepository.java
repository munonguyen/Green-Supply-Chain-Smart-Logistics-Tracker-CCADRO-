package com.ccadro.chat.repository;

import java.sql.Timestamp;
import java.util.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.ccadro.chat.entity.ChatSocketSession;

@Repository
public class ChatSocketSessionRepository {
    private final JdbcTemplate db;

    public ChatSocketSessionRepository(JdbcTemplate db) {
        this.db = db;
    }

    public ChatSocketSession save(ChatSocketSession s) {
        s.setId(s.getSocketSessionId());
        db.update(
                "INSERT INTO chat_socket_session(socket_session_id,username,connected_at) VALUES (?,?,?) ON"
                        + " DUPLICATE KEY UPDATE username=VALUES(username),connected_at=VALUES(connected_at)",
                s.getSocketSessionId(),
                s.getUsername(),
                Timestamp.from(s.getConnectedAt()));
        return s;
    }

    public Optional<ChatSocketSession> findBySocketSessionId(String id) {
        return query("SELECT * FROM chat_socket_session WHERE socket_session_id=?", id).stream()
                .findFirst();
    }

    public List<ChatSocketSession> findAllByUsernameIn(Collection<String> users) {
        if (users.isEmpty()) return List.of();
        return query(
                "SELECT * FROM chat_socket_session WHERE username IN ("
                        + String.join(",", Collections.nCopies(users.size(), "?"))
                        + ")",
                users.toArray());
    }

    private List<ChatSocketSession> query(String sql, Object... args) {
        return db.query(
                sql,
                (r, n) -> new ChatSocketSession(
                        r.getString("socket_session_id"),
                        r.getString("socket_session_id"),
                        r.getString("username"),
                        r.getTimestamp("connected_at").toInstant()),
                args);
    }

    public void deleteBySocketSessionId(String id) {
        db.update("DELETE FROM chat_socket_session WHERE socket_session_id=?", id);
    }
}
