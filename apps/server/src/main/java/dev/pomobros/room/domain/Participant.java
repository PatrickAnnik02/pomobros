package dev.pomobros.room.domain;

import dev.pomobros.shared.id.ParticipantId;
import java.time.Instant;
import java.util.Objects;

/**
 * A participant of a room (SPEC §3.2). The role is not stored here: the room derives it from its {@code hostId}, so
 * there is always exactly one host.
 *
 * @param joinedAt when they joined, in epoch-millisecond precision; it decides who receives the host role first
 */
public record Participant(ParticipantId id, Nickname nickname, TokenHash tokenHash, Instant joinedAt) {

    public Participant {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(nickname, "nickname");
        Objects.requireNonNull(tokenHash, "tokenHash");
        Objects.requireNonNull(joinedAt, "joinedAt");
    }
}
