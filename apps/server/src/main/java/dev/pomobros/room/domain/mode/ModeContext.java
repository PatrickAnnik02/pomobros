package dev.pomobros.room.domain.mode;

import dev.pomobros.room.domain.RoomSettings;
import java.time.Instant;
import java.util.Objects;

/** What a mode may read from its room while it handles a command. */
public record ModeContext(RoomSettings settings, Instant now) {

    public ModeContext {
        Objects.requireNonNull(settings, "settings");
        Objects.requireNonNull(now, "now");
    }
}
