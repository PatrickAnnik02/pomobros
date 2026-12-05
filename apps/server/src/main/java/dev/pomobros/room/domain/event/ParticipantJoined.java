package dev.pomobros.room.domain.event;

import dev.pomobros.room.domain.Nickname;
import dev.pomobros.room.domain.Role;
import dev.pomobros.shared.id.ParticipantId;
import java.time.Instant;
import java.util.Objects;

/** A participant entered the room ({@code PARTICIPANT_JOINED}). */
public record ParticipantJoined(ParticipantId participantId, Nickname nickname, Role role, Instant joinedAt)
        implements DomainEvent {

    public ParticipantJoined {
        Objects.requireNonNull(participantId, "participantId");
        Objects.requireNonNull(nickname, "nickname");
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(joinedAt, "joinedAt");
    }
}
