package dev.pomobros.room.application.port;

import dev.pomobros.room.domain.Room;
import dev.pomobros.room.domain.RoomCode;
import dev.pomobros.shared.id.RoomId;
import java.util.List;
import java.util.Optional;

/**
 * Where live rooms are kept (SPEC §2). The MVP keeps them in memory (ADR 0003): the repository holds the aggregates
 * themselves, which {@code RoomService} only changes under the room's lock. A persistent adapter would add a save after
 * each change; the domain would not change.
 */
public interface RoomRepository {

    /** Adds a new room. Returns false, adding nothing, if another live room already has its id or its code. */
    boolean add(Room room);

    Optional<Room> findById(RoomId id);

    Optional<Room> findByCode(RoomCode code);

    /** The ids of every live room, for the safety sweep of deadlines. */
    List<RoomId> ids();
}
