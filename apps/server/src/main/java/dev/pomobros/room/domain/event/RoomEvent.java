package dev.pomobros.room.domain.event;

import java.util.Objects;

/**
 * A {@link DomainEvent} with the room version after applying it (SPEC §3.3, invariant 1). Versions of one room are
 * consecutive, starting at 1 for its first event, so a client detects a gap (SPEC §4.7).
 */
public record RoomEvent(long version, DomainEvent event) {

    public RoomEvent {
        Objects.requireNonNull(event, "event");
        if (version < 1) {
            throw new IllegalArgumentException("event versions start at 1: " + version);
        }
    }
}
