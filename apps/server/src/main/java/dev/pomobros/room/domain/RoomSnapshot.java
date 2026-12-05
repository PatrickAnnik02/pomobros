package dev.pomobros.room.domain;

import dev.pomobros.room.domain.mode.ModeSnapshot;
import dev.pomobros.shared.id.ParticipantId;
import dev.pomobros.shared.id.RoomId;
import java.util.List;
import java.util.Objects;

/**
 * Immutable picture of a room at one version: what snapshots and previews are built from (SPEC §4.2, §4.6). The room
 * itself is only touched under its lock; this copy can travel anywhere.
 *
 * @param participants in the order they joined
 */
public record RoomSnapshot(
        RoomId id,
        RoomCode code,
        int capacity,
        RoomSettings settings,
        ParticipantId hostId,
        List<Participant> participants,
        ModeSnapshot mode,
        long version) {

    public RoomSnapshot {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(settings, "settings");
        Objects.requireNonNull(hostId, "hostId");
        Objects.requireNonNull(mode, "mode");
        participants = List.copyOf(participants);
    }

    public Role roleOf(ParticipantId participantId) {
        return participantId.equals(hostId) ? Role.HOST : Role.MEMBER;
    }
}
