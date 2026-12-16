package com.ccadro.chat.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Plain model mapped by explicit SQL repositories. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Preference {
    private String id;
    private String username;
    private String conversationId;
    private boolean pinned;
    private boolean muted;
}
