package dev.pomobros.room.application;

import dev.pomobros.room.application.port.DeadlineScheduler;
import dev.pomobros.room.application.port.RoomEventPublisher;
import dev.pomobros.room.application.port.RoomRepository;
import dev.pomobros.room.application.port.TokenIssuer;
import dev.pomobros.room.application.port.TokenIssuer.IssuedToken;
import dev.pomobros.room.domain.DurationLimits;
import dev.pomobros.room.domain.NewParticipant;
import dev.pomobros.room.domain.Nickname;
import dev.pomobros.room.domain.Participant;
import dev.pomobros.room.domain.Room;
import dev.pomobros.room.domain.RoomCode;
import dev.pomobros.room.domain.RoomRules;
import dev.pomobros.room.domain.RoomSettings;
import dev.pomobros.room.domain.RoomSnapshot;
import dev.pomobros.room.domain.TokenHash;
import dev.pomobros.room.domain.event.RoomEvent;
import dev.pomobros.room.domain.mode.ModeCommand;
import dev.pomobros.room.domain.mode.SynchronousMode;
import dev.pomobros.shared.error.DomainException;
import dev.pomobros.shared.error.ErrorCode;
import dev.pomobros.shared.id.ParticipantId;
import dev.pomobros.shared.id.RoomId;
import java.time.Instant;
import java.time.InstantSource;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.random.RandomGenerator;

/**
 * Use cases of a room (SPEC §2, §5.2). Every change of a room runs under its lock and follows the same steps: catch up
 * with what is due, publish those events, apply the change, publish its events, and schedule the next wake-up. Catch-up
 * events are published even when the change that follows is rejected.
 *
 * <p>Plain Java: the infrastructure wires it with its adapters.
 */
public final class RoomService {

    /** Attempts to find a free room code before giving up; 32⁶ codes make a collision rare already. */
    static final int CODE_ATTEMPTS = 10;

    private final RoomRepository rooms;
    private final DeadlineScheduler scheduler;
    private final RoomEventPublisher publisher;
    private final TokenIssuer tokens;
    private final InstantSource clock;
    private final RandomGenerator random;
    private final RoomRules rules;
    private final DurationLimits durationLimits;
    private final RoomLocks locks = new RoomLocks();

    /**
     * @param random source of room codes; a cryptographically secure one in production (SPEC §3.2)
     * @param durationLimits the minimum durations of the active profile (SPEC §3.2)
     */
    public RoomService(
            RoomRepository rooms,
            DeadlineScheduler scheduler,
            RoomEventPublisher publisher,
            TokenIssuer tokens,
            InstantSource clock,
            RandomGenerator random,
            RoomRules rules,
            DurationLimits durationLimits) {
        this.rooms = Objects.requireNonNull(rooms, "rooms");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.publisher = Objects.requireNonNull(publisher, "publisher");
        this.tokens = Objects.requireNonNull(tokens, "tokens");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.random = Objects.requireNonNull(random, "random");
        this.rules = Objects.requireNonNull(rules, "rules");
        this.durationLimits = Objects.requireNonNull(durationLimits, "durationLimits");
    }

    /**
     * Creates a room in the synchronous mode, with its creator as host ({@code POST /api/rooms}).
     *
     * @throws DomainException {@link ErrorCode#VALIDATION_FAILED} if a duration is below the profile's minimum
     */
    public RoomAccess createRoom(Nickname nickname, RoomSettings settings) {
        Objects.requireNonNull(nickname, "nickname");
        durationLimits.check(settings);
        ParticipantId hostId = newParticipantId();
        IssuedToken token = tokens.issue();
        NewParticipant host = new NewParticipant(hostId, nickname, token.hash());
        for (int attempt = 0; attempt < CODE_ATTEMPTS; attempt++) {
            Room room = Room.create(
                    new RoomId(UUID.randomUUID()),
                    RoomCode.generate(random),
                    rules,
                    settings,
                    SynchronousMode::new,
                    host,
                    clock.instant());
            if (rooms.add(room)) {
                return new RoomAccess(room.id(), room.code(), hostId, token.token());
            }
        }
        throw new IllegalStateException("no free room code after " + CODE_ATTEMPTS + " attempts");
    }

    /**
     * Joins a room with a new identity ({@code POST /api/rooms/{code}/participants}) and tells the room.
     *
     * @throws DomainException {@link ErrorCode#ROOM_NOT_FOUND}, {@link ErrorCode#ROOM_FULL} or
     *     {@link ErrorCode#NICKNAME_TAKEN}
     */
    public RoomAccess join(RoomCode code, Nickname nickname) {
        Objects.requireNonNull(nickname, "nickname");
        Room found = findByCode(code);
        return change(found.id(), (room, now) -> {
            ParticipantId participantId = newParticipantId();
            IssuedToken token = tokens.issue();
            publish(room, room.join(new NewParticipant(participantId, nickname, token.hash()), now));
            return new RoomAccess(room.id(), room.code(), participantId, token.token());
        });
    }

    /** The room as it is now, by code, for the lobby preview ({@code GET /api/rooms/{code}}). */
    public RoomSnapshot preview(RoomCode code) {
        return snapshot(findByCode(code).id());
    }

    /** The room as it is now, after applying what is due ({@code ROOM_SNAPSHOT}). */
    public RoomSnapshot snapshot(RoomId roomId) {
        return change(roomId, (room, now) -> room.snapshot());
    }

    /**
     * Hands the room as it is now to {@code sender} while the room is still locked. A snapshot sent this way reaches
     * its client before any event of a later version, because those can only be published after the lock is released
     * (SPEC §4.3, snapshot on subscribe).
     */
    public void sendSnapshot(RoomId roomId, Consumer<RoomSnapshot> sender) {
        Objects.requireNonNull(sender, "sender");
        change(roomId, (room, now) -> {
            sender.accept(room.snapshot());
            return null;
        });
    }

    /** The current version, for private messages that change nothing ({@code TIME_PONG}, {@code COMMAND_REJECTED}). */
    public long currentVersion(RoomId roomId) {
        return change(roomId, (room, now) -> room.version());
    }

    /**
     * Finds the participant a reconnect token belongs to (STOMP {@code CONNECT}).
     *
     * @throws DomainException {@link ErrorCode#ROOM_NOT_FOUND} or {@link ErrorCode#INVALID_TOKEN}
     */
    public ParticipantId authenticate(RoomId roomId, String token) {
        Objects.requireNonNull(token, "token");
        TokenHash hash = TokenHash.of(token);
        return change(
                roomId,
                (room, now) -> room.participantByToken(hash)
                        .map(Participant::id)
                        .orElseThrow(() ->
                                new DomainException(ErrorCode.INVALID_TOKEN, "the token is not valid in this room")));
    }

    /**
     * Applies a command of the room's mode sent by a participant ({@code timer.*}).
     *
     * @throws DomainException if the room does not exist or a rule rejects the command; what was due is applied and
     *     published anyway
     */
    public void handle(RoomId roomId, ParticipantId actor, ModeCommand command) {
        Objects.requireNonNull(actor, "actor");
        Objects.requireNonNull(command, "command");
        change(roomId, (room, now) -> {
            publish(room, room.handle(command, actor, now));
            return null;
        });
    }

    /** Applies what is due in a room. The scheduler calls it when a deadline arrives. */
    public void advance(RoomId roomId) {
        try {
            change(roomId, (room, now) -> null);
        } catch (DomainException e) {
            if (e.code() != ErrorCode.ROOM_NOT_FOUND) {
                throw e;
            }
            // The room is gone: nothing left to advance.
        }
    }

    /**
     * Safety net (SPEC §5.2): applies what is due in every room whose wake-up was lost. Rooms with nothing due are not
     * changed.
     */
    public void sweep() {
        Instant now = clock.instant();
        for (RoomId roomId : rooms.ids()) {
            boolean due = locks.withLock(
                    roomId,
                    () -> rooms.findById(roomId)
                            .flatMap(Room::nextDeadline)
                            .filter(deadline -> !deadline.isAfter(now))
                            .isPresent());
            if (due) {
                advance(roomId);
            }
        }
    }

    /**
     * Runs {@code action} on the room under its lock, after catching up with what is due, and schedules the next
     * wake-up afterwards, whether the action succeeds or not.
     */
    private <T> T change(RoomId roomId, Change<T> action) {
        Objects.requireNonNull(roomId, "roomId");
        return locks.withLock(roomId, () -> {
            Room room = rooms.findById(roomId)
                    .orElseThrow(() -> new DomainException(ErrorCode.ROOM_NOT_FOUND, "no live room " + roomId));
            Instant now = clock.instant();
            try {
                publish(room, room.advanceIfDue(now));
                return action.apply(room, now);
            } finally {
                reschedule(room);
            }
        });
    }

    private void publish(Room room, List<RoomEvent> events) {
        if (!events.isEmpty()) {
            publisher.publish(room.id(), events);
        }
    }

    private void reschedule(Room room) {
        RoomId roomId = room.id();
        room.nextDeadline()
                .ifPresentOrElse(
                        at -> scheduler.schedule(roomId, at, () -> advance(roomId)), () -> scheduler.cancel(roomId));
    }

    private Room findByCode(RoomCode code) {
        Objects.requireNonNull(code, "code");
        return rooms.findByCode(code)
                .orElseThrow(() -> new DomainException(ErrorCode.ROOM_NOT_FOUND, "no live room with code " + code));
    }

    private static ParticipantId newParticipantId() {
        return new ParticipantId(UUID.randomUUID());
    }

    boolean isLockedByCurrentThread(RoomId roomId) {
        return locks.isHeldByCurrentThread(roomId);
    }

    /** A change of one room at one instant, run under the room's lock. */
    @FunctionalInterface
    private interface Change<T> {

        T apply(Room room, Instant now);
    }
}
