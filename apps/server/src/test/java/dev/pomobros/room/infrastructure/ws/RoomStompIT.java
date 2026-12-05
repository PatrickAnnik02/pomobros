package dev.pomobros.room.infrastructure.ws;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import dev.pomobros.room.application.RoomAccess;
import dev.pomobros.room.application.RoomService;
import dev.pomobros.room.domain.Nickname;
import dev.pomobros.room.domain.RoomSettings;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;

/**
 * The real-time protocol end to end (SPEC §4.3–§4.6): authentication at CONNECT, the snapshot on subscribe, commands,
 * automatic transitions, private answers and errors. Every message is checked against the contract by
 * {@link StompTestClient}.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class RoomStompIT {

    private static final String COMMAND_ID = "0b9e5f2a-6c1d-4e8b-a3f7-9d2c1b0e4f68";

    @LocalServerPort
    private int port;

    @Autowired
    private RoomService roomService;

    private final List<StompTestClient> clients = new ArrayList<>();

    @AfterEach
    void closeClients() {
        clients.forEach(StompTestClient::close);
    }

    private RoomAccess createRoom(RoomSettings settings) {
        return roomService.createRoom(Nickname.of("Ana"), settings);
    }

    private RoomAccess createRoom() {
        return createRoom(RoomSettings.defaults());
    }

    private RoomAccess join(RoomAccess room, String nickname) {
        return roomService.join(room.code(), Nickname.of(nickname));
    }

    private StompTestClient connect(RoomAccess access) {
        StompTestClient client = StompTestClient.join(port, access.roomId().toString(), access.reconnectToken());
        clients.add(client);
        return client;
    }

    private StompTestClient connectWith(String protocol, String roomId, String token) {
        StompTestClient client = StompTestClient.connect(port, protocol, roomId, token);
        clients.add(client);
        return client;
    }

    private static String command(String payload) {
        return "{\"commandId\":\"" + UUID.randomUUID() + "\",\"payload\":" + payload + "}";
    }

    private static String type(JsonNode message) {
        return message.get("type").asString();
    }

    private static long version(JsonNode message) {
        return message.get("version").asLong();
    }

    @Test
    void subscribing_sendsTheSnapshotPrivately_thenEventsReachEveryone() {
        RoomAccess host = createRoom();
        RoomAccess beto = join(host, "Beto");
        String roomId = host.roomId().toString();

        StompTestClient anaClient = connect(host);
        JsonNode anaSnapshot = anaClient.next();
        StompTestClient betoClient = connect(beto);
        JsonNode betoSnapshot = betoClient.next();

        assertThat(type(anaSnapshot)).isEqualTo("ROOM_SNAPSHOT");
        assertThat(version(anaSnapshot)).isEqualTo(1);
        assertThat(anaSnapshot.at("/payload/you/participantId").asString())
                .isEqualTo(host.participantId().toString());
        assertThat(anaSnapshot.at("/payload/participants")).hasSize(2);
        assertThat(betoSnapshot.at("/payload/you/participantId").asString())
                .isEqualTo(beto.participantId().toString());

        anaClient.send(roomId, "timer.start", command("{}"));

        for (StompTestClient client : List.of(anaClient, betoClient)) {
            JsonNode changed = client.next();
            assertThat(type(changed)).isEqualTo("PHASE_CHANGED");
            assertThat(changed.at("/payload/cause").asString()).isEqualTo("START");
            assertThat(version(changed)).isEqualTo(2);
            assertThat(changed.get("roomId").asString()).isEqualTo(roomId);
        }
    }

    @Test
    void aJoinAfterConnecting_isAnnouncedToTheRoom() {
        RoomAccess host = createRoom();
        StompTestClient anaClient = connect(host);
        anaClient.next("ROOM_SNAPSHOT");

        RoomAccess beto = join(host, "Beto");

        JsonNode joined = anaClient.next();
        assertThat(type(joined)).isEqualTo("PARTICIPANT_JOINED");
        assertThat(joined.at("/payload/participant/participantId").asString())
                .isEqualTo(beto.participantId().toString());
        assertThat(joined.at("/payload/participant/role").asString()).isEqualTo("MEMBER");
    }

    @Test
    void theTimerAdvancesOnItsOwn_atTheDeadline() {
        RoomSettings oneSecond = new RoomSettings(
                Duration.ZERO,
                Duration.ofSeconds(1),
                Duration.ofSeconds(1),
                Duration.ofSeconds(1),
                4,
                OptionalInt.empty(),
                false,
                Optional.empty());
        RoomAccess host = createRoom(oneSecond);
        StompTestClient client = connect(host);
        client.next("ROOM_SNAPSHOT");

        client.send(host.roomId().toString(), "timer.start", command("{}"));
        JsonNode started = client.next("PHASE_CHANGED");
        JsonNode advanced = client.next("PHASE_CHANGED");

        assertThat(started.at("/payload/timer/phase").asString()).isEqualTo("FOCUS");
        assertThat(advanced.at("/payload/cause").asString()).isEqualTo("DEADLINE");
        assertThat(advanced.at("/payload/timer/phase").asString()).isEqualTo("SHORT_BREAK");
        assertThat(version(advanced)).isEqualTo(version(started) + 1);
        assertThat(advanced.at("/payload/timer/startedAtMs").asLong())
                .isEqualTo(started.at("/payload/timer/endsAtMs").asLong());
    }

    @Test
    void aRejectedCommand_isAnsweredOnlyToItsSender() {
        RoomAccess host = createRoom();
        RoomAccess beto = join(host, "Beto");
        String roomId = host.roomId().toString();
        StompTestClient anaClient = connect(host);
        anaClient.next("ROOM_SNAPSHOT");
        StompTestClient betoClient = connect(beto);
        betoClient.next("ROOM_SNAPSHOT");

        betoClient.send(roomId, "timer.start", "{\"commandId\":\"" + COMMAND_ID + "\",\"payload\":{}}");

        JsonNode rejected = betoClient.next();
        assertThat(type(rejected)).isEqualTo("COMMAND_REJECTED");
        assertThat(rejected.at("/payload/commandId").asString()).isEqualTo(COMMAND_ID);
        assertThat(rejected.at("/payload/code").asString()).isEqualTo("NOT_HOST");
        assertThat(version(rejected)).isEqualTo(1);
        // Ana's next message is the answer to her own ping: nothing reached her in between.
        anaClient.send(roomId, "time.ping", command("{\"pingId\":1}"));
        assertThat(type(anaClient.next())).isEqualTo("TIME_PONG");
    }

    @Test
    void aCommandSentTwice_isAppliedOnce() {
        RoomAccess host = createRoom();
        String roomId = host.roomId().toString();
        StompTestClient client = connect(host);
        client.next("ROOM_SNAPSHOT");
        String start = "{\"commandId\":\"" + COMMAND_ID + "\",\"payload\":{}}";

        client.send(roomId, "timer.start", start);
        client.send(roomId, "timer.start", start);
        client.send(roomId, "time.ping", command("{\"pingId\":7}"));

        assertThat(type(client.next())).isEqualTo("PHASE_CHANGED");
        JsonNode pong = client.next();
        assertThat(type(pong)).isEqualTo("TIME_PONG");
        assertThat(version(pong)).isEqualTo(1);
    }

    @Test
    void ping_isAnsweredWithTheServerTime_andTheCurrentVersion() {
        RoomAccess host = createRoom();
        StompTestClient client = connect(host);
        client.next("ROOM_SNAPSHOT");
        long before = System.currentTimeMillis();

        client.send(host.roomId().toString(), "time.ping", command("{\"pingId\":42}"));

        JsonNode pong = client.next();
        assertThat(type(pong)).isEqualTo("TIME_PONG");
        assertThat(pong.at("/payload/pingId").asLong()).isEqualTo(42);
        assertThat(pong.at("/payload/serverTimeMs").asLong()).isBetween(before, System.currentTimeMillis());
        assertThat(version(pong)).isZero();
    }

    @Test
    void stateSync_sendsAFreshSnapshot() {
        RoomAccess host = createRoom();
        StompTestClient client = connect(host);
        client.next("ROOM_SNAPSHOT");
        client.send(host.roomId().toString(), "timer.start", command("{}"));
        client.next("PHASE_CHANGED");

        client.send(host.roomId().toString(), "state.sync", command("{}"));

        JsonNode snapshot = client.next();
        assertThat(type(snapshot)).isEqualTo("ROOM_SNAPSHOT");
        assertThat(version(snapshot)).isEqualTo(1);
        assertThat(snapshot.at("/payload/modeState/timer/status").asString()).isEqualTo("RUNNING");
    }

    @Test
    void invalidCommands_areRejectedAsValidationErrors() {
        RoomAccess host = createRoom();
        String roomId = host.roomId().toString();
        StompTestClient client = connect(host);
        client.next("ROOM_SNAPSHOT");

        client.send(roomId, "timer.start", "not json");
        JsonNode unreadable = client.next();
        client.send(roomId, "timer.start", "{\"payload\":{}}");
        JsonNode withoutId = client.next();
        String skipId = UUID.randomUUID().toString();
        client.send(roomId, "timer.skip", "{\"commandId\":\"" + skipId + "\",\"payload\":{}}");
        JsonNode skipWithoutSeq = client.next();
        String extraId = UUID.randomUUID().toString();
        client.send(roomId, "timer.start", "{\"commandId\":\"" + extraId + "\",\"payload\":{\"force\":true}}");
        JsonNode extraParameter = client.next();
        String pingId = UUID.randomUUID().toString();
        client.send(roomId, "time.ping", "{\"commandId\":\"" + pingId + "\",\"payload\":{\"pingId\":\"1\"}}");
        JsonNode pingIdAsText = client.next();
        String unknownId = UUID.randomUUID().toString();
        client.send(roomId, "timer.launch", "{\"commandId\":\"" + unknownId + "\",\"payload\":{}}");
        JsonNode unknown = client.next();

        assertThat(List.of(unreadable, withoutId, skipWithoutSeq, extraParameter, pingIdAsText, unknown))
                .allSatisfy(message -> {
                    assertThat(type(message)).isEqualTo("COMMAND_REJECTED");
                    assertThat(message.at("/payload/code").asString()).isEqualTo("VALIDATION_FAILED");
                });
        assertThat(unreadable.at("/payload/commandId").isNull()).isTrue();
        assertThat(withoutId.at("/payload/commandId").isNull()).isTrue();
        assertThat(skipWithoutSeq.at("/payload/commandId").asString()).isEqualTo(skipId);
        assertThat(extraParameter.at("/payload/commandId").asString()).isEqualTo(extraId);
        assertThat(pingIdAsText.at("/payload/commandId").asString()).isEqualTo(pingId);
        assertThat(unknown.at("/payload/commandId").asString()).isEqualTo(unknownId);
    }

    @Test
    void connect_isRejected_withTheReasonAsTheErrorMessage() {
        RoomAccess host = createRoom();
        String roomId = host.roomId().toString();
        String token = host.reconnectToken();
        RoomAccess other = createRoom();

        assertThat(connectWith("2", roomId, token).nextErrorCode()).isEqualTo("UNSUPPORTED_PROTOCOL_VERSION");
        assertThat(connectWith(null, roomId, token).nextErrorCode()).isEqualTo("UNSUPPORTED_PROTOCOL_VERSION");
        assertThat(connectWith("1", UUID.randomUUID().toString(), token).nextErrorCode())
                .isEqualTo("ROOM_NOT_FOUND");
        assertThat(connectWith("1", "not-a-room", token).nextErrorCode()).isEqualTo("ROOM_NOT_FOUND");
        assertThat(connectWith("1", roomId, null).nextErrorCode()).isEqualTo("INVALID_TOKEN");
        assertThat(connectWith("1", roomId, other.reconnectToken()).nextErrorCode())
                .isEqualTo("INVALID_TOKEN");
        assertThat(clients).noneMatch(StompTestClient::isConnected);
    }

    @Test
    void aDestinationOfAnotherRoom_closesTheSession() {
        RoomAccess host = createRoom();
        RoomAccess other = createRoom();
        StompTestClient client = connect(host);
        client.next("ROOM_SNAPSHOT");

        client.subscribe("/topic/rooms/" + other.roomId());

        assertThat(client.nextErrorCode()).isEqualTo("FORBIDDEN_DESTINATION");
        client.awaitClosed();
    }

    @Test
    void sendingToAnotherRoom_closesTheSession_andChangesNothing() {
        RoomAccess host = createRoom();
        RoomAccess other = createRoom();
        StompTestClient client = connect(host);
        client.next("ROOM_SNAPSHOT");

        client.send(other.roomId().toString(), "timer.start", command("{}"));

        assertThat(client.nextErrorCode()).isEqualTo("FORBIDDEN_DESTINATION");
        client.awaitClosed();
        assertThat(roomService.currentVersion(other.roomId())).isZero();
    }

    @Test
    void theSnapshotIsFollowedByEveryLaterEvent_inOrder_evenWhileTheRoomChanges() throws Exception {
        RoomAccess host = createRoom();
        String roomId = host.roomId().toString();
        List<RoomAccess> members = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            members.add(join(host, "M" + i));
        }
        StompTestClient hostClient = connect(host);
        hostClient.next("ROOM_SNAPSHOT");
        AtomicBoolean running = new AtomicBoolean(true);
        Thread busy = Thread.ofVirtual().start(() -> {
            for (int i = 0; i < 300 && running.get(); i++) {
                hostClient.send(roomId, "timer.start", command("{}"));
                hostClient.send(roomId, "timer.stop", command("{}"));
            }
        });

        List<StompTestClient> memberClients = new ArrayList<>();
        try {
            for (RoomAccess member : members) {
                memberClients.add(connect(member));
            }
        } finally {
            running.set(false);
            busy.join();
        }
        // The host's frames are handled in order: the answer to this ping comes after all its commands.
        hostClient.send(roomId, "time.ping", command("{\"pingId\":1}"));
        long last = version(hostClient.next("TIME_PONG"));

        for (StompTestClient client : memberClients) {
            List<JsonNode> received = new ArrayList<>();
            await().atMost(StompTestClient.TIMEOUT).untilAsserted(() -> {
                received.addAll(client.drain());
                assertThat(received).isNotEmpty();
                assertThat(version(received.getLast())).isEqualTo(last);
            });
            // An event published while the subscription was being registered may come first; it is already in
            // the snapshot, and the client discards it (SPEC §4.3, §4.7). Nothing after the snapshot is missing.
            int snapshotAt = -1;
            for (int i = 0; i < received.size() && snapshotAt < 0; i++) {
                if (type(received.get(i)).equals("ROOM_SNAPSHOT")) {
                    snapshotAt = i;
                }
            }
            assertThat(snapshotAt).as("a snapshot").isNotNegative();
            long snapshotVersion = version(received.get(snapshotAt));
            assertThat(received.subList(0, snapshotAt))
                    .allSatisfy(early -> assertThat(version(early)).isLessThanOrEqualTo(snapshotVersion));
            for (int i = snapshotAt + 1; i < received.size(); i++) {
                assertThat(version(received.get(i))).isEqualTo(version(received.get(i - 1)) + 1);
            }
        }
    }
}
