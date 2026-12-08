package dev.pomobros.room.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;

import dev.pomobros.contract.ContractSchemas;
import dev.pomobros.shared.error.DomainException;
import dev.pomobros.shared.error.ErrorCode;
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
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Every error of the HTTP API carries a stable code (SPEC §4.2), also the ones Spring MVC answers itself and the
 * unexpected ones. Each response is validated against {@code rest/problem.schema.json}.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(ProblemDetailsIT.Failures.class)
class ProblemDetailsIT {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    /** Endpoints that fail on purpose, only in this test. */
    @TestConfiguration
    @RestController
    static class Failures {

        @GetMapping("/api/test/unexpected")
        String unexpected() {
            throw new IllegalStateException("secret internal detail");
        }

        @GetMapping("/api/test/websocket-only-code")
        String webSocketOnlyCode() {
            throw new DomainException(ErrorCode.NOT_HOST, "only the host can do this");
        }
    }

    private record Response(int status, String contentType, JsonNode body) {}

    private Response send(String method, String path, String contentType, String body) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Accept", "application/json, application/problem+json")
                .method(method, body == null ? BodyPublishers.noBody() : BodyPublishers.ofString(body));
        if (contentType != null) {
            request.header("Content-Type", contentType);
        }
        try {
            HttpResponse<String> response = http.send(request.build(), BodyHandlers.ofString());
            return new Response(
                    response.statusCode(),
                    response.headers().firstValue("Content-Type").orElse(""),
                    JSON.readTree(response.body()));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static void assertProblem(Response response, int status, String code) {
        assertThat(response.status()).isEqualTo(status);
        assertThat(response.contentType()).startsWith("application/problem+json");
        assertThat(ContractSchemas.validate("rest/problem.schema.json", response.body()))
                .as("%s", response.body())
                .isEmpty();
        assertThat(response.body().get("code").asString()).isEqualTo(code);
        assertThat(response.body().get("status").asInt()).isEqualTo(status);
    }

    @Test
    void anUnsupportedMethod_isABadRequest_withStatus405() {
        assertProblem(send("DELETE", "/api/rooms", null, null), 405, "BAD_REQUEST");
    }

    @Test
    void anUnsupportedMediaType_isABadRequest_withStatus415() {
        assertProblem(send("POST", "/api/rooms", "text/plain", "nickname=Ana"), 415, "BAD_REQUEST");
    }

    @Test
    void aRouteThatDoesNotExist_isABadRequest_withStatus404() {
        assertProblem(send("GET", "/api/nope", null, null), 404, "BAD_REQUEST");
    }

    @Test
    void anUnexpectedFailure_isAnInternalError_withoutItsDetails() {
        Response response = send("GET", "/api/test/unexpected", null, null);

        assertProblem(response, 500, "INTERNAL_ERROR");
        assertThat(response.body().toString()).doesNotContain("secret");
    }

    @Test
    void aDomainErrorThatHttpDoesNotUse_isAnInternalError() {
        assertProblem(send("GET", "/api/test/websocket-only-code", null, null), 500, "INTERNAL_ERROR");
    }
}
