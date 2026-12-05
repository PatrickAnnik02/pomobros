package dev.pomobros.room.domain;

import static org.assertj.core.api.Assertions.assertThat;

import dev.pomobros.room.domain.event.PhaseChanged;
import dev.pomobros.room.domain.event.RoomEvent;
import dev.pomobros.room.domain.event.TimerPaused;
import dev.pomobros.room.domain.mode.SynchronousMode;
import dev.pomobros.room.domain.mode.TimerCommand;
import dev.pomobros.room.domain.timer.Phase;
import dev.pomobros.room.domain.timer.TimerSnapshot;
import dev.pomobros.room.domain.timer.TimerState.Running;
import dev.pomobros.room.domain.timer.TransitionCause;
import dev.pomobros.shared.error.DomainException;
import dev.pomobros.shared.error.ErrorCode;
import dev.pomobros.shared.id.ParticipantId;
import dev.pomobros.shared.id.RoomId;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.Tuple;
import net.jqwik.api.constraints.IntRange;

/**
 * Invariants of SPEC §3.3 that the room owns (versions, capacity, host, unique nicknames) and the strict-mode
 * restrictions, under random joins, commands from random participants and time jumps.
 */
class RoomPropertiesTest {

    private static final Instant T0 = Instant.parse("2026-12-05T10:00:00Z");
    private static final List<String> NICKNAMES =
            List.of("Ana", "ana", "ANA", "Tomi", "tomi", "Lu", "Sofi", "Juan", "Mica", "Leo", "Ema", "Valen");

    sealed interface Op {}

    record Join(int nicknameIndex) implements Op {}

    record Command(int actorIndex, TimerCommand command) implements Op {}

    /** A skip that targets the current phase, or one that already ended. */
    record SkipCommand(int actorIndex, boolean stale) implements Op {}

    record Advance(long millis) implements Op {}

    @Property(tries = 500)
    void invariantsHoldAfterEveryStep(
            @ForAll("settings") RoomSettings settings,
            @ForAll @IntRange(min = 1, max = 16) int capacity,
            @ForAll("operations") List<Op> operations) {
        Room room = Room.create(
                new RoomId(UUID.randomUUID()),
                RoomCode.parse("K7M2QX"),
                new RoomRules(capacity),
                settings,
                SynchronousMode::new,
                newcomer("Host"),
                T0);
        Instant now = T0;

        for (Op op : operations) {
            if (op instanceof Advance(long millis)) {
                now = now.plusMillis(millis);
            }
            assertConsecutive(room, room.version(), room.advanceIfDue(now));
            assertThat(room.mode().isDue(now))
                    .as("nothing is due after the catch-up")
                    .isFalse();

            long versionBefore = room.version();
            int participantsBefore = room.participants().size();
            TimerSnapshot timerBefore = timer(room);
            try {
                List<RoomEvent> events = apply(room, op, now);
                assertConsecutive(room, versionBefore, events);
                assertStrictRestrictions(room.settings(), timerBefore, events);
            } catch (DomainException rejected) {
                assertThat(room.version()).as("a rejected call changes nothing").isEqualTo(versionBefore);
                assertThat(room.participants()).hasSize(participantsBefore);
                assertThat(timer(room)).isEqualTo(timerBefore);
                if (rejected.code() == ErrorCode.NOT_ALLOWED_IN_STRICT_FOCUS) {
                    assertThat(room.settings().strict()).isTrue();
                }
            }
            assertRoomInvariants(room);
        }
    }

    private static List<RoomEvent> apply(Room room, Op op, Instant now) {
        List<Participant> participants = room.participants();
        return switch (op) {
            case Join(int index) -> room.join(newcomer(NICKNAMES.get(index)), now);
            case Command(int actorIndex, TimerCommand command) -> {
                ParticipantId actor =
                        participants.get(actorIndex % participants.size()).id();
                yield room.handle(command, actor, now);
            }
            case SkipCommand(int actorIndex, boolean stale) -> {
                ParticipantId actor =
                        participants.get(actorIndex % participants.size()).id();
                long phaseSeq = timer(room).phaseSeq();
                yield room.handle(new TimerCommand.Skip(stale ? phaseSeq - 1 : phaseSeq), actor, now);
            }
            case Advance _ -> List.of();
        };
    }

    private static void assertConsecutive(Room room, long versionBefore, List<RoomEvent> events) {
        for (int i = 0; i < events.size(); i++) {
            assertThat(events.get(i).version())
                    .as("event versions follow the room version one by one")
                    .isEqualTo(versionBefore + 1 + i);
        }
        assertThat(room.version()).isEqualTo(versionBefore + events.size());
    }

    private static void assertStrictRestrictions(RoomSettings settings, TimerSnapshot before, List<RoomEvent> events) {
        if (!settings.strict()) {
            return;
        }
        boolean wasInFocus = before.state() instanceof Running running && running.phase() == Phase.FOCUS;
        for (RoomEvent roomEvent : events) {
            switch (roomEvent.event()) {
                case TimerPaused _ ->
                    assertThat(wasInFocus).as("no pause during a strict focus").isFalse();
                case PhaseChanged changed
                when changed.cause() == TransitionCause.SKIP ->
                    assertThat(wasInFocus).as("no skip of a strict focus").isFalse();
                default -> {}
            }
        }
    }

    private static void assertRoomInvariants(Room room) {
        List<Participant> participants = room.participants();
        assertThat(participants).hasSizeLessThanOrEqualTo(room.rules().capacity());
        assertThat(participants).extracting(Participant::id).contains(room.hostId());
        assertThat(participants)
                .filteredOn(p -> room.roleOf(p.id()) == Role.HOST)
                .hasSize(1);
        assertThat(participants).extracting(p -> p.nickname().key()).doesNotHaveDuplicates();
        assertThat(participants).extracting(Participant::tokenHash).doesNotHaveDuplicates();
    }

    private static TimerSnapshot timer(Room room) {
        return ((SynchronousMode) room.mode()).timer();
    }

    private static NewParticipant newcomer(String nickname) {
        UUID uuid = UUID.randomUUID();
        return new NewParticipant(new ParticipantId(uuid), Nickname.of(nickname), TokenHash.of("pbt_" + uuid));
    }

    @Provide
    Arbitrary<RoomSettings> settings() {
        Arbitrary<Duration> seconds = Arbitraries.longs().between(1, 120).map(Duration::ofSeconds);
        Arbitrary<Duration> planning = Arbitraries.of(Duration.ZERO, Duration.ofSeconds(30));
        Arbitrary<OptionalInt> targetCycles = Arbitraries.integers()
                .between(1, 3)
                .map(OptionalInt::of)
                .injectNull(0.5)
                .map(target -> target == null ? OptionalInt.empty() : target);
        return Combinators.combine(
                        planning,
                        seconds,
                        seconds,
                        seconds,
                        Arbitraries.integers().between(2, 4),
                        targetCycles,
                        Arbitraries.of(true, false))
                .as((p, focus, shortBreak, longBreak, every, target, strict) ->
                        new RoomSettings(p, focus, shortBreak, longBreak, every, target, strict, Optional.empty()));
    }

    @Provide
    Arbitrary<List<Op>> operations() {
        Arbitrary<Integer> actor = Arbitraries.integers().between(0, 15);
        Arbitrary<Op> join =
                Arbitraries.integers().between(0, NICKNAMES.size() - 1).map(Join::new);
        Arbitrary<Op> command = Combinators.combine(
                        actor,
                        Arbitraries.of(
                                new TimerCommand.Start(),
                                new TimerCommand.Pause(),
                                new TimerCommand.Resume(),
                                new TimerCommand.Stop(),
                                new TimerCommand.Reset()))
                .as(Command::new);
        Arbitrary<Op> skip =
                Combinators.combine(actor, Arbitraries.of(true, false)).as(SkipCommand::new);
        Arbitrary<Op> advance = Arbitraries.longs().between(0, 200_000).map(Advance::new);
        Arbitrary<Op> op = Arbitraries.frequencyOf(
                Tuple.of(2, join), Tuple.of(4, command), Tuple.of(2, skip), Tuple.of(3, advance));
        return op.list().ofMaxSize(60);
    }
}
