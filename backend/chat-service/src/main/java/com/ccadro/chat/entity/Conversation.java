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
public class Conversation {
    private String id;
    private Long version;
    private String type;
    private String title;
    private String owner;
    private List<String> members = new ArrayList<>();
    private String containerCode;
    private String shipmentCode;
    private Instant createdAt;
}
