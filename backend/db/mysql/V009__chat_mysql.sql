-- Chat uses the same MySQL engine as the other services. Apply before starting Chat.
-- IDs are strings so existing Mongo exports can be imported without changing API IDs.
CREATE TABLE chat_conversation (
  id VARCHAR(100) PRIMARY KEY,
  version BIGINT NOT NULL DEFAULT 0,
  type VARCHAR(10) NOT NULL,
  title VARCHAR(200) NOT NULL,
  owner VARCHAR(100) NOT NULL,
  container_code VARCHAR(100),
  shipment_code VARCHAR(100),
  created_at DATETIME(6) NOT NULL,
  CHECK (type IN ('DM', 'GROUP'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_bin;

CREATE TABLE chat_member (
  conversation_id VARCHAR(100) NOT NULL,
  username VARCHAR(100) NOT NULL,
  PRIMARY KEY (conversation_id, username),
  INDEX chat_member_user (username, conversation_id),
  FOREIGN KEY (conversation_id) REFERENCES chat_conversation(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_bin;

CREATE TABLE chat_message (
  id VARCHAR(100) PRIMARY KEY,
  conversation_id VARCHAR(100) NOT NULL,
  sender_username VARCHAR(100) NOT NULL,
  sender_name VARCHAR(200) NOT NULL,
  sender_role VARCHAR(50) NOT NULL,
  message_text TEXT NOT NULL,
  message_type VARCHAR(30) NOT NULL,
  metadata JSON NOT NULL,
  created_at DATETIME(6) NOT NULL,
  INDEX chat_message_timeline (conversation_id, created_at DESC, id DESC),
  FOREIGN KEY (conversation_id, sender_username) REFERENCES chat_member(conversation_id, username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_bin;

CREATE TABLE chat_message_read (
  message_id VARCHAR(100) NOT NULL,
  username VARCHAR(100) NOT NULL,
  PRIMARY KEY (message_id, username),
  FOREIGN KEY (message_id) REFERENCES chat_message(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_bin;

CREATE TABLE chat_reaction (
  message_id VARCHAR(100) NOT NULL,
  username VARCHAR(100) NOT NULL,
  emoji VARCHAR(16) NOT NULL,
  PRIMARY KEY (message_id, username, emoji),
  FOREIGN KEY (message_id) REFERENCES chat_message(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_bin;

CREATE TABLE chat_preference (
  id VARCHAR(100) PRIMARY KEY,
  username VARCHAR(100) NOT NULL,
  conversation_id VARCHAR(100) NOT NULL,
  pinned BOOLEAN NOT NULL DEFAULT FALSE,
  muted BOOLEAN NOT NULL DEFAULT FALSE,
  UNIQUE KEY chat_preference_user (username, conversation_id),
  FOREIGN KEY (conversation_id, username) REFERENCES chat_member(conversation_id, username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_bin;

CREATE TABLE chat_socket_session (
  socket_session_id VARCHAR(100) PRIMARY KEY,
  username VARCHAR(100) NOT NULL,
  connected_at DATETIME(6) NOT NULL,
  INDEX chat_socket_user (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_bin;
