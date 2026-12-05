package dev.pomobros.room.infrastructure.ws;

import dev.pomobros.room.application.port.RoomEventPublisher;
import dev.pomobros.room.domain.event.RoomEvent;
import dev.pomobros.room.infrastructure.protocol.ProtocolMapper;
import dev.pomobros.room.infrastructure.protocol.ServerMessage;
import dev.pomobros.shared.id.RoomId;
import java.time.InstantSource;
import java.util.List;
import org.springframework.messaging.simp.SimpMessageSendingOperations;

/**
 * Publishes room events to {@code /topic/rooms/{roomId}} (SPEC §4.6). The in-memory broker only enqueues them, and
 * {@code preservePublishOrder} keeps their order per session (ADR 0008).
 */
public final class StompRoomEventPublisher implements RoomEventPublisher {

    private final SimpMessageSendingOperations messaging;
    private final InstantSource clock;

    public StompRoomEventPublisher(SimpMessageSendingOperations messaging, InstantSource clock) {
        this.messaging = messaging;
        this.clock = clock;
    }

    @Override
    public void publish(RoomId roomId, List<RoomEvent> events) {
        String destination = Destinations.topic(roomId);
        for (RoomEvent event : events) {
            ServerMessage message = new ServerMessage(
                    ProtocolMapper.toPayload(event.event()),
                    roomId.toString(),
                    event.version(),
                    clock.instant().toEpochMilli());
            messaging.convertAndSend(destination, message);
        }
    }
}
