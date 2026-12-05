package dev.pomobros.room.domain;

import dev.pomobros.room.domain.event.DomainEvent;
import dev.pomobros.room.domain.event.ParticipantJoined;
import dev.pomobros.room.domain.event.RoomEvent;
import dev.pomobros.room.domain.mode.ModeCommand;
import dev.pomobros.room.domain.mode.ModeContext;
import dev.pomobros.room.domain.mode.RoomMode;
import dev.pomobros.shared.error.DomainException;
import dev.pomobros.shared.error.ErrorCode;
import dev.pomobros.shared.id.ParticipantId;
import dev.pomobros.shared.id.RoomId;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * Aggregate root of a study room (SPEC §3.2): participants, host, settings and a {@link RoomMode} that structures time.
 * It resolves what every mode shares and delegates time to the mode.
 *
 * <p>Contract:
 *
 * <ul>
 *   <li><b>Catch-up first.</b> Before any other call at {@code now}, the caller applies {@link #advanceIfDue(Instant)};
 *       a mutation with something due fails with {@link IllegalStateException}. Its events are published even if the
 *       command that follows is rejected.
 *   <li><b>Versions.</b> A new room has version 0. Every event increments it by 1 and carries the result
 *       ({@link RoomEvent}), so the events of a room are numbered 1, 2, 3… in the order they happened.
 *   <li><b>Atomic.</b> A rejected call throws {@link DomainException} and changes nothing.
 *   <li>Instants are truncated to milliseconds, the precision of the protocol (ADR 0014).
 * </ul>
 *
 * <p>Not thread-safe: the application serializes every call under the room's lock (ADR 0008).
 */
public final class Room {

    private final RoomId id;
    private final RoomCode code;
    private final RoomRules rules;
    private final RoomSettings settings;
    private final RoomMode mode;
    private final Instant createdAt;
    private final ParticipantId hostId;
    private final Map<ParticipantId, Participant> participants = new LinkedHashMap<>();
    private final Map<NicknameKey, ParticipantId> nicknames = new HashMap<>();
    private final Map<TokenHash, ParticipantId> tokens = new HashMap<>();
    private long version;

    private Room(
            RoomId id,
            RoomCode code,
            RoomRules rules,
            RoomSettings settings,
            RoomMode mode,
            Instant createdAt,
            Participant host) {
        this.id = id;
        this.code = code;
        this.rules = rules;
        this.settings = settings;
        this.mode = mode;
        this.createdAt = createdAt;
        this.hostId = host.id();
        add(host);
    }

    /**
     * Creates a room with its creator as host and only participant. No event: nobody is subscribed yet, and the first
     * snapshot shows the room as created (version 0).
     *
     * @param modeFactory builds the mode from the settings, so that both always agree (for example
     *     {@code SynchronousMode::new})
     */
    public static Room create(
            RoomId id,
            RoomCode code,
            RoomRules rules,
            RoomSettings settings,
            Function<RoomSettings, ? extends RoomMode> modeFactory,
            NewParticipant host,
            Instant now) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(rules, "rules");
        Objects.requireNonNull(settings, "settings");
        Objects.requireNonNull(modeFactory, "modeFactory");
        Objects.requireNonNull(host, "host");
        Instant at = millis(now);
        RoomMode mode = Objects.requireNonNull(modeFactory.apply(settings), "mode");
        return new Room(id, code, rules, settings, mode, at, toParticipant(host, at));
    }

    /**
     * Adds a participant with a new identity, as {@link Role#MEMBER}. If the room is full the answer is
     * {@link ErrorCode#ROOM_FULL}, even if the nickname is also taken: choosing another one would not help.
     *
     * @throws DomainException {@link ErrorCode#ROOM_FULL} or {@link ErrorCode#NICKNAME_TAKEN}
     * @throws IllegalArgumentException if the id or the token hash already belong to a participant
     */
    public List<RoomEvent> join(NewParticipant newcomer, Instant now) {
        Objects.requireNonNull(newcomer, "newcomer");
        Instant at = millis(now);
        requireNothingDue(at);
        if (participants.containsKey(newcomer.id()) || tokens.containsKey(newcomer.tokenHash())) {
            throw new IllegalArgumentException("participant " + newcomer.id() + " or its token already exist");
        }
        if (participants.size() >= rules.capacity()) {
            throw new DomainException(
                    ErrorCode.ROOM_FULL, "the room already has " + rules.capacity() + " participants");
        }
        if (nicknames.containsKey(newcomer.nickname().key())) {
            throw new DomainException(
                    ErrorCode.NICKNAME_TAKEN, "nickname", "the nickname is already in use in this room");
        }
        Participant participant = toParticipant(newcomer, at);
        add(participant);
        return stamp(List.of(new ParticipantJoined(participant.id(), participant.nickname(), Role.MEMBER, at)));
    }

    /**
     * Applies a command of the mode sent by {@code actor}, after checking that the actor may send it.
     *
     * @throws DomainException {@link ErrorCode#NOT_HOST}, or whatever the mode rejects it with
     * @throws IllegalArgumentException if {@code actor} is not a participant: the application only lets participants
     *     send commands
     */
    public List<RoomEvent> handle(ModeCommand command, ParticipantId actor, Instant now) {
        Objects.requireNonNull(command, "command");
        Instant at = millis(now);
        requireNothingDue(at);
        requireParticipant(actor);
        if (command.requiresHost() && !actor.equals(hostId)) {
            throw new DomainException(ErrorCode.NOT_HOST, "only the host can send " + command);
        }
        return stamp(mode.handle(command, new ModeContext(settings, at)));
    }

    /** Applies everything that is due at {@code now}, such as the end of a phase. Empty if nothing was due. */
    public List<RoomEvent> advanceIfDue(Instant now) {
        return stamp(mode.advanceIfDue(millis(now)));
    }

    /** The earliest instant at which something becomes due; the scheduler calls {@link #advanceIfDue} then. */
    public Optional<Instant> nextDeadline() {
        return mode.nextDeadline();
    }

    /** Immutable picture of the room as it is now. */
    public RoomSnapshot snapshot() {
        return new RoomSnapshot(id, code, rules.capacity(), settings, hostId, participants(), mode.snapshot(), version);
    }

    public RoomId id() {
        return id;
    }

    public RoomCode code() {
        return code;
    }

    public RoomRules rules() {
        return rules;
    }

    public RoomSettings settings() {
        return settings;
    }

    public RoomMode mode() {
        return mode;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public long version() {
        return version;
    }

    public ParticipantId hostId() {
        return hostId;
    }

    /** The participants, in the order they joined. */
    public List<Participant> participants() {
        return List.copyOf(participants.values());
    }

    public Optional<Participant> participant(ParticipantId participantId) {
        return Optional.ofNullable(participants.get(participantId));
    }

    /** The participant a reconnect token belongs to, found by its hash. */
    public Optional<Participant> participantByToken(TokenHash tokenHash) {
        return Optional.ofNullable(tokens.get(tokenHash)).map(participants::get);
    }

    /** @throws IllegalArgumentException if {@code participantId} is not a participant */
    public Role roleOf(ParticipantId participantId) {
        requireParticipant(participantId);
        return participantId.equals(hostId) ? Role.HOST : Role.MEMBER;
    }

    private void add(Participant participant) {
        participants.put(participant.id(), participant);
        nicknames.put(participant.nickname().key(), participant.id());
        tokens.put(participant.tokenHash(), participant.id());
    }

    private List<RoomEvent> stamp(List<DomainEvent> events) {
        List<RoomEvent> stamped = new ArrayList<>(events.size());
        for (DomainEvent event : events) {
            stamped.add(new RoomEvent(++version, event));
        }
        return List.copyOf(stamped);
    }

    private void requireNothingDue(Instant now) {
        if (mode.isDue(now)) {
            throw new IllegalStateException(
                    "something is due at " + now + "; apply advanceIfDue(now) before changing the room");
        }
    }

    private void requireParticipant(ParticipantId participantId) {
        Objects.requireNonNull(participantId, "participantId");
        if (!participants.containsKey(participantId)) {
            throw new IllegalArgumentException("not a participant of room " + id + ": " + participantId);
        }
    }

    private static Participant toParticipant(NewParticipant newcomer, Instant joinedAt) {
        return new Participant(newcomer.id(), newcomer.nickname(), newcomer.tokenHash(), joinedAt);
    }

    private static Instant millis(Instant instant) {
        return Objects.requireNonNull(instant, "now").truncatedTo(ChronoUnit.MILLIS);
    }
}
