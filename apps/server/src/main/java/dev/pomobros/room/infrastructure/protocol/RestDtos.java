package dev.pomobros.room.infrastructure.protocol;

import dev.pomobros.room.infrastructure.protocol.CommonDtos.SettingsInput;

/** Bodies of the HTTP API ({@code rest/*} schemas of {@code packages/protocol}). */
public final class RestDtos {

    private RestDtos() {}

    public record CreateRoomRequest(String nickname, SettingsInput settings) {}

    public record JoinRoomRequest(String nickname) {}

    public record RoomAccess(String roomId, String code, String joinUrl, ParticipantCredentials participant) {}

    public record ParticipantCredentials(String participantId, String reconnectToken) {

        @Override
        public String toString() {
            return "ParticipantCredentials[participantId=" + participantId + "]";
        }
    }

    public record RoomPreview(
            String roomId,
            String code,
            String mode,
            int participantCount,
            int capacity,
            String phase,
            boolean strict,
            boolean goalsEnabled) {}
}
