package com.ccadro.chat.entity;

import java.time.Instant;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ChatSocketSession {
    private String id;
    private String socketSessionId;
    private String username;
    private Instant connectedAt;
}
