package dev.pomobros.room.infrastructure.ws;

import dev.pomobros.room.application.RoomService;
import dev.pomobros.room.infrastructure.protocol.ProtocolMapper;
import dev.pomobros.shared.error.DomainException;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageHandler;
import org.springframework.messaging.simp.broker.SimpleBrokerMessageHandler;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ExecutorChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;

/**
 * Sends a private {@code ROOM_SNAPSHOT} when a session subscribes to its room topic (SPEC §4.3).
 *
 * <p>It acts once the broker has registered the subscription, and builds and sends the snapshot under the room's lock.
 * So every event is either already in the snapshot (version ≤ the snapshot's) or delivered after it through the new
 * subscription: the client never misses one in between.
 */
public final class SnapshotOnSubscribe implements ExecutorChannelInterceptor {

    private final ObjectProvider<RoomService> roomService;
    private final ObjectProvider<PrivateMessages> privateMessages;

    /** Looked up lazily: both depend on the messaging infrastructure this interceptor is part of. */
    public SnapshotOnSubscribe(
            ObjectProvider<RoomService> roomService, ObjectProvider<PrivateMessages> privateMessages) {
        this.roomService = roomService;
        this.privateMessages = privateMessages;
    }

    @Override
    public void afterMessageHandled(
            Message<?> message, MessageChannel channel, MessageHandler handler, @Nullable Exception ex) {
        if (ex != null || !(handler instanceof SimpleBrokerMessageHandler)) {
            return;
        }
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null
                || accessor.getCommand() != StompCommand.SUBSCRIBE
                || !(accessor.getUser() instanceof RoomPrincipal principal)
                || Destinations.roomOfTopic(accessor.getDestination()).isEmpty()) {
            return;
        }
        String sessionId = accessor.getSessionId();
        try {
            roomService
                    .getObject()
                    .sendSnapshot(
                            principal.roomId(),
                            snapshot -> privateMessages
                                    .getObject()
                                    .send(
                                            principal,
                                            sessionId,
                                            snapshot.version(),
                                            ProtocolMapper.toSnapshotPayload(snapshot, principal.participantId())));
        } catch (DomainException e) {
            // The room closed between the CONNECT and the SUBSCRIBE: there is nothing to show.
        }
    }
}
