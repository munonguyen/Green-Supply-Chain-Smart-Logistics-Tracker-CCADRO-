package com.ccadro.chat.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.temporal.ChronoUnit;
import java.util.*;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.ccadro.chat.entity.Conversation;

@Repository
public class ConversationRepository {
    private final JdbcTemplate db;

    public ConversationRepository(JdbcTemplate db) {
        this.db = db;
    }

    private Conversation map(ResultSet r, int row) throws SQLException {
        var c = new Conversation();
        c.setId(r.getString("id"));
        c.setVersion(r.getLong("version"));
        c.setType(r.getString("type"));
        c.setTitle(r.getString("title"));
        c.setOwner(r.getString("owner"));
        c.setContainerCode(r.getString("container_code"));
        c.setShipmentCode(r.getString("shipment_code"));
        c.setCreatedAt(r.getTimestamp("created_at").toInstant());
        c.setMembers(new ArrayList<>());
        return c;
    }

    private List<Conversation> withMembers(List<Conversation> rows) {
        if (rows.isEmpty()) return rows;
        // Finish/release the outer JDBC query before borrowing a connection for details.
        // Querying inside RowMapper can exhaust a pool when all callers hold outer rows.
        Map<String, Conversation> byId = new HashMap<>();
        rows.forEach(c -> byId.put(c.getId(), c));
        String placeholders = String.join(",", Collections.nCopies(rows.size(), "?"));
        db.query(
                "SELECT conversation_id,username FROM chat_member WHERE conversation_id IN ("
                        + placeholders
                        + ") ORDER BY conversation_id,username",
                (org.springframework.jdbc.core.RowCallbackHandler) r ->
                        byId.get(r.getString("conversation_id")).getMembers().add(r.getString("username")),
                rows.stream().map(Conversation::getId).toArray());
        return rows;
    }

    public Conversation findByIdAndMember(String id, String username) {
        var rows = withMembers(db.query(
                "SELECT c.* FROM chat_conversation c JOIN chat_member m ON m.conversation_id=c.id"
                        + " WHERE c.id=? AND m.username=?",
                this::map,
                id,
                username));
        return rows.isEmpty() ? null : rows.get(0);
    }

    public List<Conversation> findByMember(String username) {
        return withMembers(db.query(
                "SELECT c.* FROM chat_conversation c JOIN chat_member m ON m.conversation_id=c.id WHERE"
                        + " m.username=? ORDER BY c.created_at DESC,c.id DESC LIMIT 200",
                this::map,
                username));
    }

    @Transactional
    public Conversation insert(Conversation c) {
        c.setVersion(0L);
        c.setCreatedAt(c.getCreatedAt().truncatedTo(ChronoUnit.MICROS));
        db.update(
                "INSERT INTO"
                        + " chat_conversation(id,version,type,title,owner,container_code,shipment_code,created_at)"
                        + " VALUES (?,0,?,?,?,?,?,?)",
                c.getId(),
                c.getType(),
                c.getTitle(),
                c.getOwner(),
                c.getContainerCode(),
                c.getShipmentCode(),
                Timestamp.from(c.getCreatedAt()));
        for (String member : c.getMembers())
            db.update("INSERT INTO chat_member(conversation_id,username) VALUES (?,?)", c.getId(), member);
        return c;
    }

    /**
     * Version check and membership additions commit together; stale writers cannot lose an invite.
     */
    @Transactional
    public Conversation save(Conversation c) {
        int changed = db.update(
                "UPDATE chat_conversation SET version=version+1 WHERE id=? AND version=?", c.getId(), c.getVersion());
        if (changed != 1) throw new OptimisticLockingFailureException("Conversation changed");
        for (String member : c.getMembers())
            db.update(
                    "INSERT INTO chat_member(conversation_id,username) VALUES (?,?) ON DUPLICATE KEY UPDATE"
                            + " username=VALUES(username)",
                    c.getId(),
                    member);
        c.setVersion(c.getVersion() + 1);
        return c;
    }
}
