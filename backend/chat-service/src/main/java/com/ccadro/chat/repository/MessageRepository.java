package com.ccadro.chat.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.chat.entity.Message;
import com.ccadro.chat.utils.MessageCursor;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

@Repository
public class MessageRepository {
    private final JdbcTemplate db;
    private final ObjectMapper json;

    public MessageRepository(JdbcTemplate db, ObjectMapper json) {
        this.db = db;
        this.json = json;
    }

    private Message map(ResultSet r, int row) throws SQLException {
        var m = new Message();
        m.setId(r.getString("id"));
        m.setConversationId(r.getString("conversation_id"));
        m.setSenderUsername(r.getString("sender_username"));
        m.setSenderName(r.getString("sender_name"));
        m.setSenderRole(r.getString("sender_role"));
        m.setMessageText(r.getString("message_text"));
        m.setMessageType(r.getString("message_type"));
        m.setCreatedAt(r.getTimestamp("created_at").toInstant());
        try {
            m.setMetadata(json.readValue(r.getString("metadata"), new TypeReference<Map<String, Object>>() {}));
        } catch (JsonProcessingException ex) {
            throw new SQLException("Invalid message metadata", ex);
        }
        return m;
    }

    private List<Message> withDetails(List<Message> rows) {
        if (rows.isEmpty()) return rows;
        // Hydrate the bounded page after its ResultSet/connection has been released.
        // Two batched reads replace nested per-row queries and never require a second
        // connection while every caller is already holding one from the same pool.
        Map<String, Message> byId = new HashMap<>();
        rows.forEach(m -> byId.put(m.getId(), m));
        String placeholders = String.join(",", Collections.nCopies(rows.size(), "?"));
        Object[] ids = rows.stream().map(Message::getId).toArray();
        db.query(
                "SELECT message_id,username FROM chat_message_read WHERE message_id IN (" + placeholders + ")",
                (RowCallbackHandler)
                        r -> byId.get(r.getString("message_id")).getReadBy().add(r.getString("username")),
                ids);
        db.query(
                "SELECT message_id,emoji,username FROM chat_reaction WHERE message_id IN (" + placeholders + ")",
                (RowCallbackHandler) reaction -> byId.get(reaction.getString("message_id"))
                        .getReactions()
                        .computeIfAbsent(reaction.getString("emoji"), ignored -> new HashSet<>())
                        .add(reaction.getString("username")),
                ids);
        return rows;
    }

    private Message one(String sql, Object... args) {
        var rows = withDetails(db.query(sql, this::map, args));
        return rows.isEmpty() ? null : rows.get(0);
    }

    public Message findLatest(String id) {
        return one(
                "SELECT * FROM chat_message WHERE conversation_id=? ORDER BY created_at DESC,id DESC LIMIT" + " 1", id);
    }

    public long countUnread(String id, String user) {
        return db.queryForObject(
                "SELECT COUNT(*) FROM chat_message m WHERE conversation_id=? AND NOT EXISTS (SELECT 1 FROM"
                        + " chat_message_read r WHERE r.message_id=m.id AND r.username=?)",
                Long.class,
                id,
                user);
    }

    public List<Message> findPage(String id, MessageCursor.Position cursor, int limit) {
        if (cursor == null)
            return withDetails(db.query(
                    "SELECT * FROM chat_message WHERE conversation_id=? ORDER BY created_at DESC,id DESC" + " LIMIT ?",
                    this::map,
                    id,
                    limit + 1));
        return withDetails(db.query(
                "SELECT * FROM chat_message WHERE conversation_id=? AND (created_at<? OR (created_at=?"
                        + " AND id<?)) ORDER BY created_at DESC,id DESC LIMIT ?",
                this::map,
                id,
                Timestamp.from(cursor.createdAt()),
                Timestamp.from(cursor.createdAt()),
                cursor.messageId(),
                limit + 1));
    }

    @Transactional
    public Message insert(Message m) {
        m.setCreatedAt(m.getCreatedAt().truncatedTo(ChronoUnit.MICROS));
        String metadata;
        try {
            metadata = json.writeValueAsString(m.getMetadata());
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Invalid message metadata", ex);
        }
        db.update(
                "INSERT INTO"
                        + " chat_message(id,conversation_id,sender_username,sender_name,sender_role,message_text,message_type,metadata,created_at)"
                        + " VALUES (?,?,?,?,?,?,?,?,?)",
                m.getId(),
                m.getConversationId(),
                m.getSenderUsername(),
                m.getSenderName(),
                m.getSenderRole(),
                m.getMessageText(),
                m.getMessageType(),
                metadata,
                Timestamp.from(m.getCreatedAt()));
        for (String user : m.getReadBy())
            db.update("INSERT INTO chat_message_read(message_id,username) VALUES (?,?)", m.getId(), user);
        return m;
    }

    public Message findById(String id) {
        return one("SELECT * FROM chat_message WHERE id=?", id);
    }

    public Message findByIdAndConversation(String id, String room) {
        return one("SELECT * FROM chat_message WHERE id=? AND conversation_id=?", id, room);
    }

    @Transactional
    public long markReadThrough(String room, String user, Message through) {
        return db.update(
                "INSERT INTO chat_message_read(message_id,username) SELECT id,? FROM chat_message WHERE"
                        + " conversation_id=? AND (created_at<? OR (created_at=? AND id<=?)) ON DUPLICATE KEY"
                        + " UPDATE username=VALUES(username)",
                user,
                room,
                Timestamp.from(through.getCreatedAt()),
                Timestamp.from(through.getCreatedAt()),
                through.getId());
    }

    @Transactional
    public boolean updateReaction(String room, String message, String user, String emoji, boolean active) {
        // Lock the message so existence and reaction changes form one transaction.
        if (db.queryForList(
                        "SELECT id FROM chat_message WHERE id=? AND conversation_id=? FOR UPDATE",
                        String.class,
                        message,
                        room)
                .isEmpty()) return false;
        if (active)
            db.update(
                    "INSERT INTO chat_reaction(message_id,username,emoji) VALUES (?,?,?) ON DUPLICATE KEY"
                            + " UPDATE username=VALUES(username)",
                    message,
                    user,
                    emoji);
        else db.update("DELETE FROM chat_reaction WHERE message_id=? AND username=? AND emoji=?", message, user, emoji);
        return true;
    }
}
