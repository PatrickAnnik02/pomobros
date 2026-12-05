package dev.pomobros.room.infrastructure.config;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Service configuration under {@code pomobros.*} (SPEC §3.2, "Constantes de dominio").
 *
 * @param publicUrl base of the links people share ({@code joinUrl} = publicUrl + {@code /r/{code}})
 * @param allowedOrigins origins (patterns allowed) from which a browser may open the WebSocket; empty allows only the
 *     server's own origin
 */
@ConfigurationProperties("pomobros")
public record PomobrosProperties(
        @DefaultValue("http://localhost:8080") URI publicUrl,
        @DefaultValue List<String> allowedOrigins,
        @DefaultValue RoomProperties room,
        @DefaultValue TimerProperties timer) {

    /** @param capacity maximum number of participants of a room */
    public record RoomProperties(@DefaultValue("16") int capacity) {}

    /**
     * @param allowShortDurations lowers the minimum focus and break durations to 1 s (profiles {@code dev},
     *     {@code test} and {@code e2e})
     * @param sweepInterval how often the safety sweep looks for lost deadlines
     */
    public record TimerProperties(
            @DefaultValue("false") boolean allowShortDurations,
            @DefaultValue("5s") Duration sweepInterval) {}
}
