package dev.pomobros.room.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

/**
 * A shared room link opened directly loads the SPA (SPEC §2). The test classpath has a stand-in
 * {@code static/index.html}; the real one comes from the {@code spa} Maven profile.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class SpaFallbackIT {

    private static final String SPA_MARKER = "data-test=\"spa-index\"";

    private final HttpClient http = HttpClient.newHttpClient();

    @LocalServerPort
    private int port;

    private HttpResponse<String> get(String path) {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Accept", "text/html")
                .GET()
                .build();
        try {
            return http.send(request, BodyHandlers.ofString());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    @Test
    void sharedRoomLink_loadsTheSpa() {
        HttpResponse<String> response = get("/r/K7M2QX");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type"))
                .hasValueSatisfying(type -> assertThat(type).startsWith("text/html"));
        assertThat(response.body()).contains(SPA_MARKER);
    }

    @Test
    void roomLinkAsPeopleTypeIt_loadsTheSpaToo() {
        // The web normalizes the code with the preview; the server forwards any spelling.
        assertThat(get("/r/k7m2qx").body()).contains(SPA_MARKER);
    }

    @Test
    void root_loadsTheSpa() {
        HttpResponse<String> response = get("/");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains(SPA_MARKER);
    }
}
