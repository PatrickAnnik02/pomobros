package dev.pomobros.room.infrastructure.ws;

import dev.pomobros.room.infrastructure.protocol.ServerMessage;
import dev.pomobros.room.infrastructure.protocol.ServerMessage.Payload;
import java.time.InstantSource;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageSendingOperations;
import org.springframework.messaging.simp.SimpMessageType;

/**
 * Sends private messages to one STOMP session, through the participant's queue {@code /user/queue/rooms/{roomId}} (SPEC
 * §4.3). Targeting the session, not the user, keeps a second tab of the same participant from getting the first one's
 * answers.
 */
public final class PrivateMessages {

    private final SimpMessageSendingOperations messaging;
    private final InstantSource clock;

    public PrivateMessages(SimpMessageSendingOperations messaging, InstantSource clock) {
        this.messaging = messaging;
        this.clock = clock;
    }

    public void send(RoomPrincipal principal, String sessionId, long version, Payload payload) {
        ServerMessage message = new ServerMessage(
                payload, principal.roomId().toString(), version, clock.instant().toEpochMilli());
        SimpMessageHeaderAccessor headers = SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
        headers.setSessionId(sessionId);
        headers.setLeaveMutable(true);
        messaging.convertAndSendToUser(
                principal.getName(),
                Destinations.privateQueue(principal.roomId()),
                message,
                headers.getMessageHeaders());
    }
}
