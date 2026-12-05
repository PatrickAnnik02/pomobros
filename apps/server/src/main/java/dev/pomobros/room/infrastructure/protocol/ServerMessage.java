package dev.pomobros.room.infrastructure.protocol;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonTypeName;
import dev.pomobros.room.infrastructure.protocol.CommonDtos.ModeState;
import dev.pomobros.room.infrastructure.protocol.CommonDtos.Participant;
import dev.pomobros.room.infrastructure.protocol.CommonDtos.Settings;
import dev.pomobros.room.infrastructure.protocol.CommonDtos.Timer;
import java.util.List;

/**
 * A server → client STOMP message ({@code ws/server-message} schema, SPEC §4.4). The {@code type} of the envelope is
 * the name of its payload, so Jackson writes and reads it from the payload's class.
 */
@JsonPropertyOrder({"type", "roomId", "version", "serverTimeMs", "payload"})
public record ServerMessage(
        @JsonTypeInfo(use = JsonTypeInfo.Id.NAME, include = JsonTypeInfo.As.EXTERNAL_PROPERTY, property = "type")
        @JsonSubTypes({
            @JsonSubTypes.Type(Payload.RoomSnapshot.class),
            @JsonSubTypes.Type(Payload.PhaseChanged.class),
            @JsonSubTypes.Type(Payload.TimerPaused.class),
            @JsonSubTypes.Type(Payload.TimerResumed.class),
            @JsonSubTypes.Type(Payload.TimerStopped.class),
            @JsonSubTypes.Type(Payload.TimerFinished.class),
            @JsonSubTypes.Type(Payload.TimerReset.class),
            @JsonSubTypes.Type(Payload.ParticipantJoined.class),
            @JsonSubTypes.Type(Payload.CommandRejected.class),
            @JsonSubTypes.Type(Payload.TimePong.class)
        })
        Payload payload,

        String roomId,
        long version,
        long serverTimeMs) {

    public sealed interface Payload {

        @JsonTypeName("ROOM_SNAPSHOT")
        record RoomSnapshot(
                String code,
                String mode,
                int capacity,
                Settings settings,
                You you,
                String hostId,
                List<Participant> participants,
                ModeState modeState)
                implements Payload {}

        record You(String participantId) {}

        @JsonTypeName("PHASE_CHANGED")
        record PhaseChanged(String cause, Timer timer) implements Payload {}

        @JsonTypeName("TIMER_PAUSED")
        record TimerPaused(Timer timer) implements Payload {}

        @JsonTypeName("TIMER_RESUMED")
        record TimerResumed(Timer timer) implements Payload {}

        @JsonTypeName("TIMER_STOPPED")
        record TimerStopped(Timer timer) implements Payload {}

        @JsonTypeName("TIMER_FINISHED")
        record TimerFinished(Timer timer) implements Payload {}

        @JsonTypeName("TIMER_RESET")
        record TimerReset(Timer timer) implements Payload {}

        @JsonTypeName("PARTICIPANT_JOINED")
        record ParticipantJoined(Participant participant) implements Payload {}

        @JsonTypeName("COMMAND_REJECTED")
        record CommandRejected(String commandId, String code, String message) implements Payload {}

        @JsonTypeName("TIME_PONG")
        record TimePong(long pingId, long serverTimeMs) implements Payload {}
    }
}
