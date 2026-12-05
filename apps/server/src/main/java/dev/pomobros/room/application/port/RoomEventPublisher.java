package dev.pomobros.room.application.port;

import dev.pomobros.room.domain.event.RoomEvent;
import dev.pomobros.shared.id.RoomId;
import java.util.List;

/**
 * Sends room events to everyone in the room (SPEC §4.6). It is called under the room's lock, with the events in version
 * order, and must not block: publishing to the in-memory broker only enqueues (SPEC §5.2).
 */
public interface RoomEventPublisher {

    void publish(RoomId roomId, List<RoomEvent> events);
}
