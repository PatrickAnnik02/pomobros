package dev.pomobros.room.infrastructure.protocol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.pomobros.room.infrastructure.config.JacksonConfiguration;
import dev.pomobros.room.infrastructure.protocol.ClientCommandDtos.CommandEnvelope;
import dev.pomobros.room.infrastructure.protocol.ClientCommandDtos.EmptyPayload;
import dev.pomobros.room.infrastructure.protocol.ClientCommandDtos.TimePingPayload;
import dev.pomobros.room.infrastructure.protocol.ClientCommandDtos.TimerSkipPayload;
import dev.pomobros.room.infrastructure.protocol.RestDtos.CreateRoomRequest;
import dev.pomobros.room.infrastructure.protocol.RestDtos.JoinRoomRequest;
import dev.pomobros.room.infrastructure.protocol.RestDtos.RoomAccess;
import dev.pomobros.room.infrastructure.protocol.RestDtos.RoomPreview;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The server's records against the golden examples of {@code packages/protocol} (SPEC §7.1, "Contrato"). What the
 * server writes (access, preview, server messages) reads into its record and writes back to the same JSON; what it
 * reads (requests, commands) reads into its record with the strict rules of production. The examples themselves are
 * checked against the schemas in {@code ProtocolContractTest}.
 */
class ProtocolDtosContractTest {

    private static final JsonMapper JSON =
            JacksonConfiguration.readStrictly(JsonMapper.builder()).build();
    private static final Path EXAMPLES = classpathDirectory("protocol/examples");

    private static final Map<String, Class<?>> OUTPUTS = Map.of(
            "rest/room-access", RoomAccess.class,
            "rest/room-preview", RoomPreview.class,
            "ws/server-message", ServerMessage.class);

    private static final Map<String, Class<?>> COMMAND_PAYLOADS = Map.of(
            "timer.skip", TimerSkipPayload.class,
            "time.ping", TimePingPayload.class);

    static List<String> outputs() {
        return examplesUnder(OUTPUTS.keySet().stream().toList());
    }

    static List<String> requests() {
        return examplesUnder(List.of("rest/create-room-request", "rest/join-room-request"));
    }

    static List<String> commands() {
        return examplesUnder(List.of("ws/client-commands"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("outputs")
    void serverOutput_roundTripsThroughItsRecord(String example) {
        JsonNode golden = read(example);
        Class<?> type = OUTPUTS.get(example.substring(0, example.lastIndexOf('/')));

        Object record = JSON.treeToValue(golden, type);

        JsonNode written = JSON.readTree(JSON.writeValueAsString(record));

        assertThat(written).isEqualTo(golden);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("requests")
    void request_readsIntoItsRecord(String example) {
        Class<?> type =
                example.startsWith("rest/create-room-request") ? CreateRoomRequest.class : JoinRoomRequest.class;

        assertThat(JSON.treeToValue(read(example), type)).isNotNull();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("commands")
    void command_readsIntoItsEnvelopeAndPayload(String example) {
        String command = Path.of(example).getParent().getFileName().toString();

        CommandEnvelope envelope = JSON.treeToValue(read(example), CommandEnvelope.class);

        assertThat(envelope.commandId()).isNotBlank();
        assertThat(JSON.treeToValue(envelope.payload(), COMMAND_PAYLOADS.getOrDefault(command, EmptyPayload.class)))
                .isNotNull();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "{\"pingId\":\"3\"}", // a number in a string
                "{\"pingId\":3.5}", // a decimal in an integer
                "{\"pingId\":3,\"extra\":1}", // an unknown property
            })
    void reading_isAsStrictAsTheSchema(String payload) {
        assertThatThrownBy(() -> JSON.readValue(payload, TimePingPayload.class)).isInstanceOf(JacksonException.class);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"{\"nickname\":42}", "{\"nickname\":true}"})
    void reading_doesNotTurnScalarsIntoText(String body) {
        assertThatThrownBy(() -> JSON.readValue(body, JoinRoomRequest.class)).isInstanceOf(JacksonException.class);
    }

    private static List<String> examplesUnder(List<String> folders) {
        return folders.stream()
                .flatMap(folder -> {
                    try (Stream<Path> files = Files.walk(EXAMPLES.resolve(folder))) {
                        return files
                                .filter(path -> path.toString().endsWith(".json"))
                                .map(path ->
                                        EXAMPLES.relativize(path).toString().replace('\\', '/'))
                                .toList()
                                .stream();
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                })
                .sorted()
                .toList();
    }

    private static JsonNode read(String example) {
        try {
            return JSON.readTree(Files.readString(EXAMPLES.resolve(example)));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Path classpathDirectory(String name) {
        try {
            return Path.of(Objects.requireNonNull(
                            ProtocolDtosContractTest.class.getClassLoader().getResource(name), name)
                    .toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }
}
