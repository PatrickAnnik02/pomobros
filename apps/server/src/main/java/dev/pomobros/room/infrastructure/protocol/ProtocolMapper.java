package dev.pomobros.room.infrastructure.protocol;

import dev.pomobros.room.domain.ExternalLink;
import dev.pomobros.room.domain.Participant;
import dev.pomobros.room.domain.Role;
import dev.pomobros.room.domain.RoomSettings;
import dev.pomobros.room.domain.RoomSnapshot;
import dev.pomobros.room.domain.event.DomainEvent;
import dev.pomobros.room.domain.event.ParticipantJoined;
import dev.pomobros.room.domain.event.PhaseChanged;
import dev.pomobros.room.domain.event.TimerFinished;
import dev.pomobros.room.domain.event.TimerPaused;
import dev.pomobros.room.domain.event.TimerReset;
import dev.pomobros.room.domain.event.TimerResumed;
import dev.pomobros.room.domain.event.TimerStopped;
import dev.pomobros.room.domain.mode.ModeSnapshot;
import dev.pomobros.room.domain.mode.SynchronousModeSnapshot;
import dev.pomobros.room.domain.timer.Phase;
import dev.pomobros.room.domain.timer.TimerSnapshot;
import dev.pomobros.room.domain.timer.TimerState.Finished;
import dev.pomobros.room.domain.timer.TimerState.Idle;
import dev.pomobros.room.domain.timer.TimerState.Paused;
import dev.pomobros.room.domain.timer.TimerState.Running;
import dev.pomobros.room.infrastructure.protocol.CommonDtos.ModeState;
import dev.pomobros.room.infrastructure.protocol.CommonDtos.Settings;
import dev.pomobros.room.infrastructure.protocol.CommonDtos.SettingsInput;
import dev.pomobros.room.infrastructure.protocol.CommonDtos.Timer;
import dev.pomobros.room.infrastructure.protocol.CommonDtos.TimerScope;
import dev.pomobros.room.infrastructure.protocol.RestDtos.RoomPreview;
import dev.pomobros.room.infrastructure.protocol.ServerMessage.Payload;
import dev.pomobros.shared.id.ParticipantId;
import java.time.Duration;
import java.util.Optional;
import java.util.OptionalInt;

/** Translates between the domain and the contract's records (SPEC §4). */
public final class ProtocolMapper {

    private ProtocolMapper() {}

    /**
     * Settings chosen at creation: every missing field takes its default. Rejects invalid values with the domain's
     * {@code DomainException}, whose field is named as in SPEC §3.2 (for example {@code focusMs}).
     */
    public static RoomSettings toSettings(SettingsInput input) {
        RoomSettings defaults = RoomSettings.defaults();
        if (input == null) {
            return defaults;
        }
        return new RoomSettings(
                input.planningMs() == null ? defaults.planning() : Duration.ofMillis(input.planningMs()),
                input.focusMs() == null ? defaults.focus() : Duration.ofMillis(input.focusMs()),
                input.shortBreakMs() == null ? defaults.shortBreak() : Duration.ofMillis(input.shortBreakMs()),
                input.longBreakMs() == null ? defaults.longBreak() : Duration.ofMillis(input.longBreakMs()),
                input.longBreakEvery() == null ? defaults.longBreakEvery() : input.longBreakEvery(),
                input.targetCycles() == null ? OptionalInt.empty() : OptionalInt.of(input.targetCycles()),
                input.strict() == null ? defaults.strict() : input.strict(),
                input.externalLink() == null
                        ? Optional.empty()
                        : Optional.of(ExternalLink.parse(input.externalLink())));
    }

    public static Settings toDto(RoomSettings settings) {
        return new Settings(
                Math.toIntExact(settings.planning().toMillis()),
                settings.focus().toMillis(),
                settings.shortBreak().toMillis(),
                settings.longBreak().toMillis(),
                settings.longBreakEvery(),
                settings.targetCycles().isPresent() ? settings.targetCycles().getAsInt() : null,
                settings.strict(),
                settings.externalLink()
                        .map(link -> new CommonDtos.ExternalLink(link.url(), link.displayHost()))
                        .orElse(null));
    }

    public static CommonDtos.Participant toDto(Participant participant, Role role) {
        return new CommonDtos.Participant(
                participant.id().toString(),
                participant.nickname().value(),
                role.name(),
                participant.joinedAt().toEpochMilli());
    }

    public static Timer toDto(TimerSnapshot timer) {
        long seq = timer.phaseSeq();
        Long duration = timer.phaseDuration().map(Duration::toMillis).orElse(null);
        return switch (timer.state()) {
            case Running r ->
                new Timer(
                        TimerScope.ROOM,
                        "RUNNING",
                        r.phase().name(),
                        r.cycle(),
                        seq,
                        r.startedAt().toEpochMilli(),
                        r.endsAt().toEpochMilli(),
                        duration,
                        null);
            case Paused p ->
                new Timer(
                        TimerScope.ROOM,
                        "PAUSED",
                        p.phase().name(),
                        p.cycle(),
                        seq,
                        null,
                        null,
                        duration,
                        p.remaining().toMillis());
            case Idle _ -> new Timer(TimerScope.ROOM, "IDLE", null, null, seq, null, null, null, null);
            case Finished _ -> new Timer(TimerScope.ROOM, "FINISHED", null, null, seq, null, null, null, null);
        };
    }

    public static Payload.RoomSnapshot toSnapshotPayload(RoomSnapshot room, ParticipantId you) {
        return new Payload.RoomSnapshot(
                room.code().value(),
                modeName(room.mode()),
                room.capacity(),
                toDto(room.settings()),
                new Payload.You(you.toString()),
                room.hostId().toString(),
                room.participants().stream()
                        .map(p -> toDto(p, room.roleOf(p.id())))
                        .toList(),
                toDto(room.mode()));
    }

    public static RoomPreview toPreview(RoomSnapshot room) {
        return new RoomPreview(
                room.id().toString(),
                room.code().value(),
                modeName(room.mode()),
                room.participants().size(),
                room.capacity(),
                currentPhase(room.mode()).map(Phase::name).orElse(null),
                room.settings().strict(),
                room.settings().goalsEnabled());
    }

    /** The payload of the message that announces a domain event to the room (SPEC §4.6). */
    public static Payload toPayload(DomainEvent event) {
        return switch (event) {
            case ParticipantJoined joined ->
                new Payload.ParticipantJoined(new CommonDtos.Participant(
                        joined.participantId().toString(),
                        joined.nickname().value(),
                        joined.role().name(),
                        joined.joinedAt().toEpochMilli()));
            case PhaseChanged changed ->
                new Payload.PhaseChanged(changed.cause().name(), toDto(changed.timer()));
            case TimerPaused paused -> new Payload.TimerPaused(toDto(paused.timer()));
            case TimerResumed resumed -> new Payload.TimerResumed(toDto(resumed.timer()));
            case TimerStopped stopped -> new Payload.TimerStopped(toDto(stopped.timer()));
            case TimerFinished finished -> new Payload.TimerFinished(toDto(finished.timer()));
            case TimerReset reset -> new Payload.TimerReset(toDto(reset.timer()));
        };
    }

    private static ModeState toDto(ModeSnapshot mode) {
        return switch (mode) {
            case SynchronousModeSnapshot sync -> new ModeState("SYNCHRONOUS", toDto(sync.timer()));
        };
    }

    private static String modeName(ModeSnapshot mode) {
        return switch (mode) {
            case SynchronousModeSnapshot _ -> "SYNCHRONOUS";
        };
    }

    private static Optional<Phase> currentPhase(ModeSnapshot mode) {
        return switch (mode) {
            case SynchronousModeSnapshot sync ->
                switch (sync.timer().state()) {
                    case Running r -> Optional.of(r.phase());
                    case Paused p -> Optional.of(p.phase());
                    case Idle _, Finished _ -> Optional.empty();
                };
        };
    }
}
