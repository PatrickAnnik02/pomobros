package dev.pomobros.room.infrastructure.persistence;

import dev.pomobros.room.application.port.RoomRepository;
import dev.pomobros.room.domain.Room;
import dev.pomobros.room.domain.RoomCode;
import dev.pomobros.shared.id.RoomId;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/** Live rooms in memory, on a single instance (ADR 0003). Lost on restart: clients then get {@code ROOM_NOT_FOUND}. */
public final class InMemoryRoomRepository implements RoomRepository {

    private final ConcurrentMap<RoomId, Room> byId = new ConcurrentHashMap<>();
    private final ConcurrentMap<RoomCode, RoomId> idsByCode = new ConcurrentHashMap<>();

    @Override
    public boolean add(Room room) {
        // The code is claimed first and atomically, so two rooms can never share it.
        if (idsByCode.putIfAbsent(room.code(), room.id()) != null) {
            return false;
        }
        if (byId.putIfAbsent(room.id(), room) != null) {
            idsByCode.remove(room.code(), room.id());
            return false;
        }
        return true;
    }

    @Override
    public Optional<Room> findById(RoomId id) {
        return Optional.ofNullable(byId.get(id));
    }

    @Override
    public Optional<Room> findByCode(RoomCode code) {
        return Optional.ofNullable(idsByCode.get(code)).map(byId::get);
    }

    @Override
    public List<RoomId> ids() {
        return List.copyOf(byId.keySet());
    }
}
