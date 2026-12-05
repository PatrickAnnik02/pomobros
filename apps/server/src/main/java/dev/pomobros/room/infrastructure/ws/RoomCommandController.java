package dev.pomobros.room.infrastructure.ws;

import dev.pomobros.room.application.RoomService;
import dev.pomobros.room.domain.mode.TimerCommand;
import dev.pomobros.room.infrastructure.protocol.ClientCommandDtos.CommandEnvelope;
import dev.pomobros.room.infrastructure.protocol.ClientCommandDtos.EmptyPayload;
import dev.pomobros.room.infrastructure.protocol.ClientCommandDtos.TimePingPayload;
import dev.pomobros.room.infrastructure.protocol.ClientCommandDtos.TimerSkipPayload;
import dev.pomobros.room.infrastructure.protocol.ProtocolMapper;
import dev.pomobros.room.infrastructure.protocol.ServerMessage.Payload;
import dev.pomobros.shared.error.DomainException;
import dev.pomobros.shared.error.ErrorCode;
import java.security.Principal;
import java.time.InstantSource;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.messaging.converter.MessageConversionException;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.stereotype.Controller;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Client commands of phase 1 (SPEC §4.5), sent to {@code /app/rooms/{roomId}/<command>}. The destination's room was
 * already checked against the session's ({@link StompAuthInterceptor}). A rejected command gets a private
 * {@code COMMAND_REJECTED} with its {@code commandId}, or {@code null} if the body could not be read. A command whose
 * {@code commandId} the session already sent is ignored (SPEC §4.4).
 */
@Controller
public class RoomCommandController {

    private static final Pattern UUID_V4 =
            Pattern.compile("^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$");

    private final RoomService roomService;
    private final PrivateMessages privateMessages;
    private final JsonMapper json;
    private final InstantSource clock;
    private final RecentCommands recentCommands;

    public RoomCommandController(
            RoomService roomService,
            PrivateMessages privateMessages,
            JsonMapper json,
            InstantSource clock,
            RecentCommands recentCommands) {
        this.roomService = roomService;
        this.privateMessages = privateMessages;
        this.json = json;
        this.clock = clock;
        this.recentCommands = recentCommands;
    }

    @MessageMapping("/rooms/{roomId}/{command}")
    public void command(
            @DestinationVariable String command,
            JsonNode body,
            Principal user,
            @Header(SimpMessageHeaderAccessor.SESSION_ID_HEADER) String sessionId) {
        RoomPrincipal principal = (RoomPrincipal) user;
        String commandId = commandIdOf(body);
        try {
            if (commandId == null) {
                throw invalid("the command needs a commandId that is a version 4 UUID");
            }
            if (!recentCommands.firstTime(sessionId, commandId)) {
                return; // a retry of a command this session already sent
            }
            CommandEnvelope envelope = read(body, CommandEnvelope.class);
            dispatch(principal, sessionId, command, envelope.payload());
        } catch (DomainException e) {
            reject(principal, sessionId, commandId, e.code(), e.getMessage());
        }
    }

    /** A body that is not JSON never reaches {@link #command}. */
    @MessageExceptionHandler(MessageConversionException.class)
    public void unreadable(Principal user, @Header(SimpMessageHeaderAccessor.SESSION_ID_HEADER) String sessionId) {
        reject(
                (RoomPrincipal) user,
                sessionId,
                null,
                ErrorCode.VALIDATION_FAILED,
                "the command body is not valid JSON");
    }

    private void dispatch(RoomPrincipal principal, String sessionId, String command, JsonNode payload) {
        switch (command) {
            case "timer.start" -> timer(principal, payload, new TimerCommand.Start());
            case "timer.pause" -> timer(principal, payload, new TimerCommand.Pause());
            case "timer.resume" -> timer(principal, payload, new TimerCommand.Resume());
            case "timer.stop" -> timer(principal, payload, new TimerCommand.Stop());
            case "timer.reset" -> timer(principal, payload, new TimerCommand.Reset());
            case "timer.skip" -> {
                Long expected = read(payload, TimerSkipPayload.class).expectedPhaseSeq();
                if (expected == null || expected < 0) {
                    throw invalid("timer.skip needs expectedPhaseSeq, a non-negative integer");
                }
                roomService.handle(principal.roomId(), principal.participantId(), new TimerCommand.Skip(expected));
            }
            case "time.ping" -> {
                Long pingId = read(payload, TimePingPayload.class).pingId();
                if (pingId == null || pingId < 0) {
                    throw invalid("time.ping needs pingId, a non-negative integer");
                }
                long serverTimeMs = clock.instant().toEpochMilli();
                long version = roomService.currentVersion(principal.roomId());
                privateMessages.send(principal, sessionId, version, new Payload.TimePong(pingId, serverTimeMs));
            }
            case "state.sync" -> {
                read(payload, EmptyPayload.class);
                roomService.sendSnapshot(
                        principal.roomId(),
                        snapshot -> privateMessages.send(
                                principal,
                                sessionId,
                                snapshot.version(),
                                ProtocolMapper.toSnapshotPayload(snapshot, principal.participantId())));
            }
            default -> throw invalid("unknown command " + command);
        }
    }

    private void timer(RoomPrincipal principal, JsonNode payload, TimerCommand command) {
        read(payload, EmptyPayload.class);
        roomService.handle(principal.roomId(), principal.participantId(), command);
    }

    private void reject(
            RoomPrincipal principal, String sessionId, @Nullable String commandId, ErrorCode code, String message) {
        long version;
        try {
            version = roomService.currentVersion(principal.roomId());
        } catch (DomainException e) {
            version = 0; // the room is gone; the version no longer means anything
        }
        privateMessages.send(
                principal, sessionId, version, new Payload.CommandRejected(commandId, code.name(), message));
    }

    private <T> T read(@Nullable JsonNode node, Class<T> type) {
        if (node == null || !node.isObject()) {
            throw invalid("expected a JSON object for " + type.getSimpleName());
        }
        try {
            return json.treeToValue(node, type);
        } catch (JacksonException e) {
            throw invalid("invalid " + type.getSimpleName() + ": " + e.getOriginalMessage());
        }
    }

    private static @Nullable String commandIdOf(JsonNode body) {
        JsonNode id = body.get("commandId");
        return id != null && id.isString() && UUID_V4.matcher(id.asString()).matches() ? id.asString() : null;
    }

    private static DomainException invalid(String message) {
        return new DomainException(ErrorCode.VALIDATION_FAILED, message);
    }
}
