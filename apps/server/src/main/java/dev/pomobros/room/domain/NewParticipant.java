package dev.pomobros.room.domain;

import dev.pomobros.shared.id.ParticipantId;
import java.util.Objects;

/**
 * Someone entering a room for the first time: the identity the application generated for them and the nickname they
 * chose. The room decides whether they get in.
 */
public record NewParticipant(ParticipantId id, Nickname nickname, TokenHash tokenHash) {

    public NewParticipant {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(nickname, "nickname");
        Objects.requireNonNull(tokenHash, "tokenHash");
    }
}
