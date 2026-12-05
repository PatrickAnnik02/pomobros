package dev.pomobros.shared.id;

import java.util.UUID;

/** Internal identifier of a room; it appears in STOMP destinations (SPEC §3.2). */
public record RoomId(UUID value) {

    public RoomId {
        UuidV4.require("roomId", value);
    }

    public static RoomId parse(String text) {
        return new RoomId(UuidV4.parse("roomId", text));
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
