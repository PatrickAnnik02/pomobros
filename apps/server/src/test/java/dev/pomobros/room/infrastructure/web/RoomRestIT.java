package dev.pomobros.room.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;

import dev.pomobros.contract.ContractSchemas;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The HTTP API of rooms end to end (SPEC §4.2): every response, success or error, is valid against its schema of
 * {@code packages/protocol}.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = "pomobros.public-url=https://pomobros.test/")
@ActiveProfiles("test")
class RoomRestIT {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String PROBLEM = "rest/problem.schema.json";

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    private record Response(int status, String contentType, String location, JsonNode body) {}

    private Response send(String method, String path, String body) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Accept", "application/json, application/problem+json");
        if (body == null) {
            request.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            request.header("Content-Type", "application/json").method(method, BodyPublishers.ofString(body));
        }
        try {
            HttpResponse<String> response = http.send(request.build(), BodyHandlers.ofString());
            return new Response(
                    response.statusCode(),
                    response.headers().firstValue("Content-Type").orElse(""),
                    response.headers().firstValue("Location").orElse(null),
                    response.body().isEmpty() ? null : JSON.readTree(response.body()));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private Response createRoom(String body) {
        return send("POST", "/api/rooms", body);
    }

    private String createdCode() {
        return createRoom("{\"nickname\":\"Ana\"}").body().get("code").asString();
    }

    private Response join(String code, String nickname) {
        return send("POST", "/api/rooms/" + code + "/participants", "{\"nickname\":\"" + nickname + "\"}");
    }

    private static void assertValid(String schema, Response response) {
        assertThat(ContractSchemas.validate(schema, response.body()))
                .as("%s: %s", schema, response.body())
                .isEmpty();
    }

    private static void assertProblem(Response response, int status, String code) {
        assertThat(response.status()).isEqualTo(status);
        assertThat(response.contentType()).startsWith("application/problem+json");
        assertValid(PROBLEM, response);
        assertThat(response.body().get("code").asString()).isEqualTo(code);
        assertThat(response.body().get("status").asInt()).isEqualTo(status);
    }

    private static void assertFieldError(Response response, String field, String code) {
        assertProblem(response, 400, "VALIDATION_FAILED");
        assertThat(response.body().get("errors").valueStream()).anySatisfy(error -> {
            assertThat(error.get("field").asString()).isEqualTo(field);
            assertThat(error.get("code").asString()).isEqualTo(code);
        });
    }

    @Test
    void createRoom_returns201_withTheAccessOfTheHost() {
        Response response = createRoom("{\"nickname\":\"Ana\",\"settings\":{\"focusMs\":1500000,\"strict\":true}}");

        assertThat(response.status()).isEqualTo(201);
        assertValid("rest/room-access.schema.json", response);
        String code = response.body().get("code").asString();
        assertThat(response.location()).isEqualTo("/api/rooms/" + code);
        assertThat(response.body().get("joinUrl").asString()).isEqualTo("https://pomobros.test/r/" + code);
        assertThat(response.body().at("/participant/reconnectToken").asString()).startsWith("pbt_");
    }

    @Test
    void preview_describesTheRoom_andAcceptsTheCodeAsPeopleTypeIt() {
        String code = createdCode();
        String typed = " " + code.toLowerCase().replace('0', 'o').replace('1', 'l') + " ";

        Response response = send("GET", "/api/rooms/" + typed.strip(), null);

        assertThat(response.status()).isEqualTo(200);
        assertValid("rest/room-preview.schema.json", response);
        assertThat(response.body().get("code").asString()).isEqualTo(code);
        assertThat(response.body().get("participantCount").asInt()).isEqualTo(1);
        assertThat(response.body().get("phase").isNull()).isTrue();
    }

    @Test
    void join_returns201_andTheRoomCountsTheNewMember() {
        String code = createdCode();

        Response response = join(code, "Beto");

        assertThat(response.status()).isEqualTo(201);
        assertValid("rest/room-access.schema.json", response);
        assertThat(response.body().get("code").asString()).isEqualTo(code);
        assertThat(send("GET", "/api/rooms/" + code, null)
                        .body()
                        .get("participantCount")
                        .asInt())
                .isEqualTo(2);
    }

    @Test
    void join_rejectsANicknameInUse_ignoringCase() {
        String code = createdCode();

        assertProblem(join(code, "ANA"), 409, "NICKNAME_TAKEN");
    }

    @Test
    void join_rejectsTheSeventeenthParticipant() {
        String code = createdCode();
        for (int i = 2; i <= 16; i++) {
            assertThat(join(code, "P" + i).status()).isEqualTo(201);
        }

        assertProblem(join(code, "P17"), 409, "ROOM_FULL");
    }

    @Test
    void anUnknownRoom_andACodeNoRoomCanHave_areNotFound() {
        assertProblem(send("GET", "/api/rooms/ZZZZZZ", null), 404, "ROOM_NOT_FOUND");
        assertProblem(send("GET", "/api/rooms/nope", null), 404, "ROOM_NOT_FOUND");
        assertProblem(join("ZZZZZZ", "Ana"), 404, "ROOM_NOT_FOUND");
    }

    @Test
    void invalidSettings_nameTheFieldWithItsPathInTheRequest() {
        assertFieldError(
                createRoom("{\"nickname\":\"Ana\",\"settings\":{\"externalLink\":\"http://discord.gg/x\"}}"),
                "settings.externalLink",
                "INVALID_EXTERNAL_LINK");
        assertFieldError(
                createRoom("{\"nickname\":\"Ana\",\"settings\":{\"focusMs\":500}}"),
                "settings.focusMs",
                "VALIDATION_FAILED");
        assertFieldError(
                createRoom("{\"nickname\":\"Ana\",\"settings\":{\"planningMs\":45000}}"),
                "settings.planningMs",
                "VALIDATION_FAILED");
    }

    @Test
    void anInvalidNickname_isAValidationError() {
        assertFieldError(createRoom("{}"), "nickname", "VALIDATION_FAILED");
        assertFieldError(createRoom("{\"nickname\":\"   \"}"), "nickname", "VALIDATION_FAILED");
    }

    @Test
    void unknownProperties_andValuesOfTheWrongType_areRejected() {
        assertFieldError(createRoom("{\"nickname\":\"Ana\",\"admin\":true}"), "admin", "VALIDATION_FAILED");
        assertFieldError(createRoom("{\"nickname\":42}"), "nickname", "VALIDATION_FAILED");
        assertFieldError(
                createRoom("{\"nickname\":\"Ana\",\"settings\":{\"focusMs\":\"1500000\"}}"),
                "settings.focusMs",
                "VALIDATION_FAILED");
        assertFieldError(
                createRoom("{\"nickname\":\"Ana\",\"settings\":{\"strict\":1}}"),
                "settings.strict",
                "VALIDATION_FAILED");
    }

    @Test
    void malformedJson_isAValidationError_withoutAField() {
        Response response = createRoom("{\"nickname\":");

        assertProblem(response, 400, "VALIDATION_FAILED");
        assertThat(response.body().has("errors")).isFalse();
    }
}
