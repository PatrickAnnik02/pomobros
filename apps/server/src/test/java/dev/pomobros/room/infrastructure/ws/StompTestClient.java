package dev.pomobros.room.infrastructure.ws;

import static org.assertj.core.api.Assertions.assertThat;

import dev.pomobros.contract.ContractSchemas;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageHeaders;
import org.springframework.messaging.converter.AbstractMessageConverter;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.util.MimeTypeUtils;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * A STOMP client for the integration tests, as the web will use the protocol (SPEC §4.3): it receives raw bytes and
 * validates every server message against {@code ws/server-message.schema.json} before the test sees it. The messages of
 * the room topic and of the private queue arrive in one queue, in the order the session receives them.
 */
final class StompTestClient implements AutoCloseable {

    static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final BlockingQueue<JsonNode> messages = new LinkedBlockingQueue<>();
    private final BlockingQueue<StompHeaders> errors = new LinkedBlockingQueue<>();
    private final CompletableFuture<Void> closed = new CompletableFuture<>();
    private final List<AssertionError> invalid = new ArrayList<>();
    private final WebSocketStompClient stomp;
    private @Nullable StompSession session;

    private StompTestClient() {
        stomp = new WebSocketStompClient(new StandardWebSocketClient());
        stomp.setMessageConverter(new RawBytes());
        stomp.setDefaultHeartbeat(new long[] {0, 0});
    }

    /** Connects with the given CONNECT headers; a {@code null} value leaves the header out. */
    static StompTestClient connect(
            int port, @Nullable String protocol, @Nullable String roomId, @Nullable String token) {
        StompTestClient client = new StompTestClient();
        StompHeaders headers = new StompHeaders();
        if (protocol != null) {
            headers.add("x-pomobros-protocol", protocol);
        }
        if (roomId != null) {
            headers.add("x-pomobros-room-id", roomId);
        }
        if (token != null) {
            headers.add("x-pomobros-token", token);
        }
        CompletableFuture<StompSession> connected = client.stomp.connectAsync(
                "ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), headers, client.new Handler());
        try {
            client.session = connected.get(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
        } catch (ExecutionException | TimeoutException e) {
            // Rejected at CONNECT: the ERROR frame is in errors().
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
        return client;
    }

    /** Connects as a participant and subscribes to the private queue and then to the room topic. */
    static StompTestClient join(int port, String roomId, String token) {
        StompTestClient client = connect(port, "1", roomId, token);
        assertThat(client.isConnected()).as("connected").isTrue();
        client.subscribe("/user/queue/rooms/" + roomId);
        client.subscribe("/topic/rooms/" + roomId);
        return client;
    }

    void subscribe(String destination) {
        session().subscribe(destination, new Frames());
    }

    /** Sends a command with a raw JSON body. */
    void send(String roomId, String command, String body) {
        StompHeaders headers = new StompHeaders();
        headers.setDestination("/app/rooms/" + roomId + "/" + command);
        headers.setContentType(MimeTypeUtils.APPLICATION_JSON);
        session().send(headers, body.getBytes(StandardCharsets.UTF_8));
    }

    /** The next message, failing if none arrives in time. */
    JsonNode next() {
        try {
            JsonNode message = messages.poll(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
            assertThat(message).as("a message within %s", TIMEOUT).isNotNull();
            return message;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    /** The next message of the given type, skipping the ones before it. */
    JsonNode next(String type) {
        return next(message -> message.get("type").asString().equals(type));
    }

    JsonNode next(Predicate<JsonNode> wanted) {
        long deadline = System.nanoTime() + TIMEOUT.toNanos();
        while (System.nanoTime() < deadline) {
            JsonNode message = next();
            if (wanted.test(message)) {
                return message;
            }
        }
        throw new AssertionError("no wanted message within " + TIMEOUT);
    }

    /** Messages that already arrived, without waiting. */
    List<JsonNode> drain() {
        List<JsonNode> drained = new ArrayList<>();
        messages.drainTo(drained);
        return drained;
    }

    /** The {@code message} header of the ERROR frame the server sent, failing if none arrives in time. */
    String nextErrorCode() {
        try {
            StompHeaders error = errors.poll(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
            assertThat(error).as("an ERROR frame within %s", TIMEOUT).isNotNull();
            return error.getFirst("message");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    boolean isConnected() {
        return session != null && session.isConnected();
    }

    /** Waits until the server closes the connection. */
    void awaitClosed() {
        try {
            closed.get(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
        } catch (ExecutionException | TimeoutException e) {
            throw new AssertionError("the server did not close the session", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    /** Fails if any message did not match the contract. */
    void assertAllMessagesValid() {
        synchronized (invalid) {
            if (!invalid.isEmpty()) {
                throw invalid.getFirst();
            }
        }
    }

    @Override
    public void close() {
        assertAllMessagesValid();
        if (isConnected()) {
            session().disconnect();
        }
        stomp.stop();
    }

    private StompSession session() {
        assertThat(session).as("session").isNotNull();
        return session;
    }

    private void receive(byte[] body) {
        JsonNode message = JSON.readTree(new String(body, StandardCharsets.UTF_8));
        var violations = ContractSchemas.validate("ws/server-message.schema.json", message);
        if (!violations.isEmpty()) {
            synchronized (invalid) {
                invalid.add(new AssertionError("invalid server message " + message + ": " + violations));
            }
        }
        messages.add(message);
    }

    private final class Frames implements StompFrameHandler {

        @Override
        public Type getPayloadType(StompHeaders headers) {
            return byte[].class;
        }

        @Override
        public void handleFrame(StompHeaders headers, @Nullable Object payload) {
            receive((byte[]) payload);
        }
    }

    private final class Handler extends StompSessionHandlerAdapter {

        @Override
        public Type getPayloadType(StompHeaders headers) {
            return byte[].class;
        }

        @Override
        public void handleFrame(StompHeaders headers, @Nullable Object payload) {
            errors.add(headers); // only ERROR frames reach the session handler
        }

        @Override
        public void handleException(
                StompSession session,
                @Nullable StompCommand command,
                StompHeaders headers,
                byte[] payload,
                Throwable exception) {
            synchronized (invalid) {
                invalid.add(new AssertionError("client failed to handle a frame", exception));
            }
        }

        @Override
        public void handleTransportError(StompSession session, Throwable exception) {
            closed.complete(null);
        }
    }

    /** Hands over the body as it came, whatever its content type: the test reads it itself. */
    private static final class RawBytes extends AbstractMessageConverter {

        RawBytes() {
            super(MimeTypeUtils.ALL);
        }

        @Override
        protected boolean supports(Class<?> clazz) {
            return clazz == byte[].class;
        }

        @Override
        protected Object convertFromInternal(
                Message<?> message, Class<?> targetClass, @Nullable Object conversionHint) {
            return message.getPayload();
        }

        @Override
        protected Object convertToInternal(
                Object payload, @Nullable MessageHeaders headers, @Nullable Object conversionHint) {
            return payload;
        }
    }
}
