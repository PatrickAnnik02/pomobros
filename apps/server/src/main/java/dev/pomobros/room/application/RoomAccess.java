package dev.pomobros.room.application;

import dev.pomobros.room.domain.RoomCode;
import dev.pomobros.shared.id.ParticipantId;
import dev.pomobros.shared.id.RoomId;
import java.util.Objects;

/** What a new participant gets when creating or joining a room: the room and their identity (SPEC §4.2). */
public record RoomAccess(RoomId roomId, RoomCode code, ParticipantId participantId, String reconnectToken) {

    public RoomAccess {
        Objects.requireNonNull(roomId, "roomId");
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(participantId, "participantId");
        Objects.requireNonNull(reconnectToken, "reconnectToken");
    }

    @Override
    public String toString() {
        return "RoomAccess[roomId=" + roomId + ", code=" + code + ", participantId=" + participantId + "]";
    }
}
