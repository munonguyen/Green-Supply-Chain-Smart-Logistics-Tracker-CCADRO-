package com.ccadro.chat.integration;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.ccadro.chat.entity.*;
import com.fasterxml.jackson.databind.*;
import com.sun.net.httpserver.HttpServer;

/** Real MySQL integration; Identity HTTP contract uses an isolated stub. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "CHAT_TEST_MYSQL_URL", matches = ".+")
class ChatIntegrationTest {
    static HttpServer identity;
    static final String DB = "ccadro_chat_test_" + UUID.randomUUID().toString().replace("-", "");
    static int socketPort;

    @org.springframework.boot.test.web.server.LocalServerPort
    int port;

    static final Set<String> revoked = java.util.concurrent.ConcurrentHashMap.newKeySet();

    @Autowired
    MockMvc http;

    @Autowired
    ObjectMapper json;

    @Autowired
    JdbcTemplate db;

    @Autowired
    com.ccadro.chat.repository.MessageRepository messages;

    @Autowired
    com.ccadro.chat.repository.ConversationRepository conversations;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) throws Exception {
        identity = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        identity.createContext("/api/v1/auth/introspect", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String user = body.contains("alice-token")
                    ? "alice"
                    : body.contains("bob-token") ? "bob" : body.contains("carol-token") ? "carol" : "";
            String result = user.isEmpty() || revoked.contains(user)
                    ? "{\"result\":{\"valid\":false}}"
                    : "{\"result\":{\"valid\":true,\"username\":\"" + user + "\",\"scope\":\"ROLE_CUSTOMER\"}}";
            byte[] bytes = result.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        identity.createContext("/api/v1/auth/chat-directory", exchange -> {
            byte[] bytes =
                    "{\"result\":[{\"username\":\"alice\",\"fullName\":\"Alice\",\"role\":\"CUSTOMER\"},{\"username\":\"bob\",\"fullName\":\"Bob\",\"role\":\"DRIVER\"},{\"username\":\"carol\",\"fullName\":\"Carol\",\"role\":\"DISPATCHER\"}]}"
                            .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        identity.start();
        try (ServerSocket free = new ServerSocket(0)) {
            socketPort = free.getLocalPort();
        }
        registry.add(
                "ccadro.identity-url",
                () -> "http://127.0.0.1:" + identity.getAddress().getPort());
        registry.add("spring.datasource.url", () -> System.getenv("CHAT_TEST_MYSQL_URL"));
        registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("CHAT_TEST_MYSQL_USER", "root"));
        registry.add("spring.datasource.password", () -> System.getenv("CHAT_TEST_MYSQL_PASSWORD"));
        // Six concurrent senders must work without borrowing nested connections in row mappers.
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> 2);
        registry.add("spring.datasource.hikari.minimum-idle", () -> 1);
        registry.add("ccadro.socket.port", () -> socketPort);
    }

    @AfterAll
    static void stop() {
        identity.stop(0);
    }

    @AfterEach
    void cleanup() {
        revoked.clear();
        for (String table : List.of(
                "chat_socket_session",
                "chat_preference",
                "chat_reaction",
                "chat_message_read",
                "chat_message",
                "chat_member",
                "chat_conversation")) db.update("DELETE FROM " + table);
    }

    String create(String type) throws Exception {
        return json.readTree(http.perform(post("/api/v1/chat/conversations")
                                .header("Authorization", "Bearer alice-token")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"type\":\"" + type + "\",\"title\":\"Test\",\"members\":[\"bob\"]}"))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .path("result")
                .path("id")
                .asText();
    }

    JsonNode send(String id, String key, String text) throws Exception {
        return json.readTree(http.perform(post("/api/v1/chat/conversations/" + id + "/messages")
                                .header("Authorization", "Bearer alice-token")
                                .header("X-Auth-Username", "carol")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json.writeValueAsString(Map.of(
                                        "clientMessageId",
                                        key,
                                        "messageText",
                                        text,
                                        "messageType",
                                        "TEXT",
                                        "senderUsername",
                                        "carol"))))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .path("result");
    }

    @Test
    void rejectsMissingRevokedAndSpoofedIdentity() throws Exception {
        http.perform(get("/api/v1/chat/conversations").header("X-Auth-Username", "alice"))
                .andExpect(status().isUnauthorized());
        http.perform(get("/api/v1/chat/conversations").header("Authorization", "Bearer revoked-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void isolatesMembersAndDeduplicatesDmAndMessages() throws Exception {
        String id = create("DM");
        assertThat(create("DM")).isEqualTo(id);
        http.perform(get("/api/v1/chat/conversations/" + id + "/messages")
                        .header("Authorization", "Bearer carol-token"))
                .andExpect(status().isNotFound());
        http.perform(post("/api/v1/chat/conversations/" + id + "/messages")
                        .header("Authorization", "Bearer carol-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clientMessageId\":\"x\",\"messageText\":\"intrude\",\"messageType\":\"TEXT\"}"))
                .andExpect(status().isNotFound());
        var first = send(id, "one", "Hello");
        var retry = send(id, "one", "Hello");
        assertThat(first.path("id").asText()).isEqualTo(retry.path("id").asText());
        assertThat(first.path("senderUsername").asText()).isEqualTo("alice");
        send(id, "two", "Hello");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM chat_message", Long.class))
                .isEqualTo(2);
        http.perform(post("/api/v1/chat/conversations/" + id + "/messages")
                        .header("Authorization", "Bearer alice-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                "{\"clientMessageId\":\"one\",\"messageText\":\"different\",\"messageType\":\"TEXT\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void paginatesAndPersistsReadReactionAndPrivatePreferences() throws Exception {
        String id = create("DM");
        send(id, "one", "1");
        send(id, "two", "2");
        send(id, "three", "3");
        String path = "/api/v1/chat/conversations/" + id;
        JsonNode page = json.readTree(
                        http.perform(get(path + "/messages?limit=2").header("Authorization", "Bearer bob-token"))
                                .andExpect(status().isOk())
                                .andReturn()
                                .getResponse()
                                .getContentAsString())
                .path("result");
        assertThat(page.path("messages").size()).isEqualTo(2);
        JsonNode older = json.readTree(http.perform(get(path + "/messages")
                                .param("cursor", page.path("nextCursor").asText())
                                .header("Authorization", "Bearer bob-token"))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .path("result");
        assertThat(older.path("messages").size()).isEqualTo(1);
        String msg = page.path("messages").get(1).path("id").asText();
        http.perform(put(path + "/read")
                        .header("Authorization", "Bearer bob-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("throughMessageId", msg))))
                .andExpect(status().isOk());
        http.perform(put(path + "/messages/" + msg + "/reaction")
                        .header("Authorization", "Bearer bob-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"emoji\":\"👍\",\"active\":true}"))
                .andExpect(status().isOk());
        var stored = messages.findById(msg);
        assertThat(stored.getReadBy()).contains("bob");
        assertThat(stored.getReactions().get("👍")).containsExactly("bob");
        http.perform(put(path + "/preferences")
                        .header("Authorization", "Bearer bob-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pinned\":true}"))
                .andExpect(status().isOk());
        http.perform(get("/api/v1/chat/preferences").header("Authorization", "Bearer alice-token"))
                .andExpect(jsonPath("$.result.length()").value(0));
        http.perform(get("/api/v1/chat/preferences").header("Authorization", "Bearer bob-token"))
                .andExpect(jsonPath("$.result[0].pinned").value(true));
    }

    @Test
    void onlyOwnerInvitesAndUnknownAccountsAndOversizedMessagesAreRejected() throws Exception {
        String id = create("GROUP"), path = "/api/v1/chat/conversations/" + id;
        http.perform(post(path + "/members")
                        .header("Authorization", "Bearer bob-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"members\":[\"carol\"]}"))
                .andExpect(status().isForbidden());
        http.perform(post(path + "/members")
                        .header("Authorization", "Bearer alice-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"members\":[\"nobody\"]}"))
                .andExpect(status().isBadRequest());
        http.perform(post(path + "/members")
                        .header("Authorization", "Bearer alice-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"members\":[\"carol\"]}"))
                .andExpect(status().isOk());
        http.perform(get(path + "/messages").header("Authorization", "Bearer carol-token"))
                .andExpect(status().isOk());
        http.perform(post(path + "/messages")
                        .header("Authorization", "Bearer alice-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "clientMessageId", "big", "messageType", "TEXT", "messageText", "x".repeat(4001)))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void importedSqlHistoryKeepsIdsReadStateAndMembershipVersion() throws Exception {
        String id = "legacy-room";
        db.update(
                "INSERT INTO chat_conversation(id,version,type,title,owner,created_at) VALUES"
                        + " (?,0,'GROUP','Legacy chat','alice','2026-01-01')",
                id);
        db.update("INSERT INTO chat_member(conversation_id,username) VALUES (?,'alice'),(?,'bob')", id, id);
        db.update(
                "INSERT INTO"
                        + " chat_message(id,conversation_id,sender_username,sender_name,sender_role,message_text,message_type,metadata,created_at)"
                        + " VALUES ('legacy-message',?,'alice','Alice','CUSTOMER','Existing"
                        + " history','TEXT','{}','2026-01-01')",
                id);
        db.update("INSERT INTO chat_message_read(message_id,username) VALUES ('legacy-message','alice')");
        db.update(
                "INSERT INTO chat_preference(id,username,conversation_id,pinned,muted) VALUES"
                        + " ('legacy-preference','bob',?,TRUE,FALSE)",
                id);
        http.perform(get("/api/v1/chat/conversations").header("Authorization", "Bearer bob-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result[0].lastMessage.messageText").value("Existing history"))
                .andExpect(jsonPath("$.result[0].unreadCount").value(1));
        http.perform(get("/api/v1/chat/preferences").header("Authorization", "Bearer bob-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result[0].pinned").value(true));
        var stale = conversations.findByIdAndMember(id, "alice");
        http.perform(post("/api/v1/chat/conversations/" + id + "/members")
                        .header("Authorization", "Bearer alice-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"members\":[\"carol\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.version").value(1));
        assertThatThrownBy(() -> conversations.save(stale))
                .isInstanceOf(org.springframework.dao.OptimisticLockingFailureException.class);
        assertThat(conversations.findByIdAndMember(id, "carol")).isNotNull();
    }

    @Test
    void rollsBackAllTablesWhenMembershipOrInitialReadWriteFails() throws Exception {
        String id = create("GROUP");
        var room = conversations.findByIdAndMember(id, "alice");
        room.setId("must-rollback");
        room.setMembers(List.of("alice", "alice"));
        assertThatThrownBy(() -> conversations.insert(room))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM chat_conversation WHERE id='must-rollback'", Long.class))
                .isZero();
        var message = new Message();
        message.setId("rollback-message");
        message.setConversationId(id);
        message.setSenderUsername("alice");
        message.setSenderName("Alice");
        message.setSenderRole("CUSTOMER");
        message.setMessageText("Rollback test");
        message.setMessageType("TEXT");
        message.setCreatedAt(java.time.Instant.now());
        message.setReadBy(Set.of("x".repeat(101)));
        assertThatThrownBy(() -> messages.insert(message))
                .isInstanceOf(org.springframework.dao.DataAccessException.class);
        assertThat(messages.findById("rollback-message")).isNull();
    }

    @Test
    void simultaneousIdenticalMessagesCommitOneRow() throws Exception {
        String id = create("DM");
        var executor = java.util.concurrent.Executors.newFixedThreadPool(6);
        try {
            var tasks = new ArrayList<java.util.concurrent.Callable<String>>();
            for (int i = 0; i < 12; i++)
                tasks.add(() ->
                        send(id, "concurrent-key", "Exactly once").path("id").asText());
            var ids = new HashSet<String>();
            for (var result : executor.invokeAll(tasks)) ids.add(result.get());
            assertThat(ids).hasSize(1);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM chat_message", Long.class))
                    .isEqualTo(1);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM chat_message_read", Long.class))
                    .isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void socketTicketRequiresAnAuthenticatedRestSession() throws Exception {
        http.perform(post("/api/v1/chat/socket-ticket")).andExpect(status().isUnauthorized());
        String ticket = ticket("alice");
        assertThat(ticket).hasSize(43).doesNotContain("alice-token");
    }

    String ticket(String user) throws Exception {
        return json.readTree(http.perform(
                                post("/api/v1/chat/socket-ticket").header("Authorization", "Bearer " + user + "-token"))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .path("result")
                .path("ticket")
                .asText();
    }

    @Test
    void socketIoPersistsAuthenticatedSessionsAndPublishesOnlyConversationMembers() throws Exception {
        String id = create("DM");
        try (var alice = socket("alice");
                var bob = socket("bob");
                var carol = socket("carol")) {
            alice.await("ready");
            bob.await("ready");
            carol.await("ready");
            assertThat(db.queryForObject("SELECT COUNT(*) FROM chat_socket_session", Long.class))
                    .isEqualTo(3);
            send(id, "socket-event", "Persist before broadcast");
            assertThat(alice.changedConversation()).isEqualTo(id);
            assertThat(bob.changedConversation()).isEqualTo(id);
            assertThat(carol.frames.poll(300, TimeUnit.MILLISECONDS)).isNull();
        }
        org.awaitility.Awaitility.await()
                .atMost(java.time.Duration.ofSeconds(3))
                .untilAsserted(
                        () -> assertThat(db.queryForObject("SELECT COUNT(*) FROM chat_socket_session", Long.class))
                                .isZero());
    }

    SocketProbe socket(String user) throws Exception {
        return new SocketProbe(user);
    }

    class SocketProbe implements AutoCloseable {
        final BlockingQueue<String> frames = new LinkedBlockingQueue<>();
        final io.socket.client.Socket client;

        SocketProbe(String user) throws Exception {
            var options = new io.socket.client.IO.Options();
            options.path = "/api/v1/chat/socket.io/";
            options.query = "ticket=" + ticket(user);
            options.transports = new String[] {"websocket"};
            options.reconnection = false;
            options.timeout = 5000;
            options.extraHeaders = Map.of("Origin", List.of("http://localhost:5173"));
            client = io.socket.client.IO.socket("http://127.0.0.1:" + socketPort, options);
            client.on("ready", ignored -> frames.offer("ready"));
            client.on("message", args -> frames.offer(args[0].toString()));
            client.on("connect_error", args -> frames.offer("connect_error:" + args[0]));
            client.connect();
        }

        String await(String type) throws Exception {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (System.nanoTime() < deadline) {
                String frame = frames.poll(100, TimeUnit.MILLISECONDS);
                if (frame == null) continue;
                if (frame.startsWith("connect_error:")) throw new AssertionError(frame);
                if (frame.equals(type)) return frame;
                if (type.equals("message") && frame.contains("conversationId")) return frame;
            }
            throw new AssertionError("No Socket.IO event: " + type);
        }

        String changedConversation() throws Exception {
            return json.readTree(await("message")).path("conversationId").asText();
        }

        @Override
        public void close() {
            client.disconnect();
            client.close();
        }
    }
}
