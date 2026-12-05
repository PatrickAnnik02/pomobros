package dev.pomobros.room.infrastructure.ws;

import dev.pomobros.shared.id.ParticipantId;
import dev.pomobros.shared.id.RoomId;
import java.security.Principal;
import java.util.Objects;

/**
 * Identity of a STOMP session, set when its {@code CONNECT} is authenticated (SPEC §4.3). Its name is the participant
 * id, which is unique across rooms, so user destinations ({@code /user/queue/...}) reach the right participant.
 */
public record RoomPrincipal(RoomId roomId, ParticipantId participantId) implements Principal {

    public RoomPrincipal {
        Objects.requireNonNull(roomId, "roomId");
        Objects.requireNonNull(participantId, "participantId");
    }

    @Override
    public String getName() {
        return participantId.toString();
    }
}
