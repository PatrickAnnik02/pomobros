package dev.pomobros.shared.id;

import java.util.UUID;

/** Identifier of a participant within a room (SPEC §3.2). */
public record ParticipantId(UUID value) {

    public ParticipantId {
        UuidV4.require("participantId", value);
    }

    public static ParticipantId parse(String text) {
        return new ParticipantId(UuidV4.parse("participantId", text));
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
