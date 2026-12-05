package dev.pomobros.room.infrastructure.ws;

import dev.pomobros.room.application.RoomService;
import dev.pomobros.shared.error.DomainException;
import dev.pomobros.shared.error.ErrorCode;
import dev.pomobros.shared.id.ParticipantId;
import dev.pomobros.shared.id.RoomId;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.util.MimeTypeUtils;

/**
 * Authenticates each {@code CONNECT} and authorizes each {@code SEND} and {@code SUBSCRIBE} (SPEC §4.3).
 *
 * <ul>
 *   <li>{@code CONNECT}: protocol version 1, a live room ({@code x-pomobros-room-id}) and a token of one of its
 *       participants ({@code x-pomobros-token}). The session gets a {@link RoomPrincipal}.
 *   <li>{@code SEND} and {@code SUBSCRIBE}: only to the destinations of the session's own room.
 * </ul>
 *
 * A refused frame is dropped and the client gets an {@code ERROR} frame whose {@code message} header is the error code;
 * the server closes the session after it. The frame is sent from here, not by throwing: with
 * {@code preserveReceiveOrder} Spring hands inbound frames to an ordered queue that only logs what an interceptor
 * throws, so a thrown rejection would never reach the client.
 */
public final class StompAuthInterceptor implements ChannelInterceptor {

    static final String PROTOCOL_HEADER = "x-pomobros-protocol";
    static final String ROOM_HEADER = "x-pomobros-room-id";
    static final String TOKEN_HEADER = "x-pomobros-token";
    static final String SUPPORTED_PROTOCOL = "1";

    private final ObjectProvider<RoomService> roomService;
    private final Supplier<MessageChannel> clientOutboundChannel;

    /**
     * Both are looked up lazily: they depend on the messaging infrastructure this interceptor is part of.
     *
     * @param clientOutboundChannel the channel of frames to clients, for the {@code ERROR} frame
     */
    public StompAuthInterceptor(
            ObjectProvider<RoomService> roomService, Supplier<MessageChannel> clientOutboundChannel) {
        this.roomService = roomService;
        this.clientOutboundChannel = clientOutboundChannel;
    }

    @Override
    public @Nullable Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }
        try {
            switch (accessor.getCommand()) {
                case CONNECT, STOMP -> accessor.setUser(authenticate(accessor));
                case SEND -> authorize(accessor, Destinations::roomOfSend);
                case SUBSCRIBE -> authorize(accessor, Destinations::roomOfSubscription);
                default -> {
                    // UNSUBSCRIBE, DISCONNECT, ACK, NACK and heart-beats need no check.
                }
            }
            return message;
        } catch (StompRejection rejection) {
            clientOutboundChannel.get().send(errorFrame(accessor.getSessionId(), rejection));
            return null;
        }
    }

    /** The {@code ERROR} frame of a rejection; Spring closes the session once it is sent. */
    static Message<byte[]> errorFrame(String sessionId, StompRejection rejection) {
        StompHeaderAccessor error = StompHeaderAccessor.create(StompCommand.ERROR);
        error.setSessionId(sessionId);
        error.setMessage(rejection.code().name());
        error.setContentType(MimeTypeUtils.TEXT_PLAIN);
        byte[] body = String.valueOf(rejection.getMessage()).getBytes(StandardCharsets.UTF_8);
        return MessageBuilder.createMessage(body, error.getMessageHeaders());
    }

    private RoomPrincipal authenticate(StompHeaderAccessor accessor) {
        String protocol = accessor.getFirstNativeHeader(PROTOCOL_HEADER);
        if (!SUPPORTED_PROTOCOL.equals(protocol)) {
            throw new StompRejection(
                    ErrorCode.UNSUPPORTED_PROTOCOL_VERSION, "protocol version " + protocol + " is not supported");
        }
        RoomId roomId = parseRoomId(accessor.getFirstNativeHeader(ROOM_HEADER));
        String token = accessor.getFirstNativeHeader(TOKEN_HEADER);
        if (token == null || token.isBlank()) {
            throw new StompRejection(ErrorCode.INVALID_TOKEN, "the CONNECT has no " + TOKEN_HEADER + " header");
        }
        try {
            ParticipantId participantId = roomService.getObject().authenticate(roomId, token);
            return new RoomPrincipal(roomId, participantId);
        } catch (DomainException e) {
            throw new StompRejection(e.code(), e.getMessage());
        }
    }

    private static RoomId parseRoomId(String header) {
        try {
            return RoomId.parse(header);
        } catch (DomainException e) {
            // An id that cannot exist names a room that does not exist.
            throw new StompRejection(ErrorCode.ROOM_NOT_FOUND, "no room can have the id " + header);
        }
    }

    private static void authorize(StompHeaderAccessor accessor, Function<String, Optional<String>> roomOf) {
        String destination = accessor.getDestination();
        boolean allowed = accessor.getUser() instanceof RoomPrincipal principal
                && roomOf.apply(destination)
                        .map(room -> room.equalsIgnoreCase(principal.roomId().toString()))
                        .orElse(false);
        if (!allowed) {
            throw new StompRejection(
                    ErrorCode.FORBIDDEN_DESTINATION, "destination " + destination + " is outside the session's room");
        }
    }
}
