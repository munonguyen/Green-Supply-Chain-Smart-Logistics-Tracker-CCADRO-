package com.ccadro.chat.entity;

import java.time.Instant;
import java.util.*;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Plain model mapped by explicit SQL repositories. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Message {
    private String id;
    private String conversationId;
    private String senderUsername;
    private String senderName;
    private String senderRole;
    private String messageText;
    private String messageType;
    private Map<String, Object> metadata = Map.of();
    private Instant createdAt;
    private Set<String> readBy = new HashSet<>();
    private Map<String, Set<String>> reactions = new HashMap<>();
}
