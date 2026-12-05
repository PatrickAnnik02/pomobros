package dev.pomobros.room.domain.timer;

import static org.assertj.core.api.Assertions.assertThat;

import dev.pomobros.room.domain.timer.TimerState.Paused;
import dev.pomobros.room.domain.timer.TimerState.Running;
import dev.pomobros.shared.error.DomainException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.Tuple;

/** Invariants of SPEC §3.3 under random plans, commands and time jumps. */
class PhaseTimerPropertiesTest {

    private static final Instant T0 = Instant.parse("2026-12-05T10:00:00Z");

    sealed interface Op {}

    record Start() implements Op {}

    record Pause() implements Op {}

    record Resume() implements Op {}

    record Skip(boolean stale) implements Op {}

    record Stop() implements Op {}

    record Reset() implements Op {}

    record Advance(long millis) implements Op {}

    @Property(tries = 500)
    void invariantsHoldAfterEveryStep(@ForAll("plans") PhasePlan plan, @ForAll("operations") List<Op> operations) {
        PhaseTimer timer = new PhaseTimer(plan);
        Instant now = T0;
        List<TimerTransition> history = new ArrayList<>();

        for (Op op : operations) {
            if (op instanceof Advance(long millis)) {
                now = now.plusMillis(millis);
            }
            // As the room does: catch up first (until nothing is due), then run the command.
            for (List<TimerTransition> batch = timer.advanceIfDue(now);
                    !batch.isEmpty();
                    batch = timer.advanceIfDue(now)) {
                history.addAll(batch);
            }
            TimerState before = timer.state();
            long seqBefore = timer.phaseSeq();
            try {
                apply(timer, op, now).ifPresent(history::add);
            } catch (DomainException rejected) {
                assertThat(timer.state())
                        .as("a rejected command changes nothing")
                        .isEqualTo(before);
                assertThat(timer.phaseSeq()).isEqualTo(seqBefore);
            }
            assertStateInvariants(timer);
        }
        assertHistoryInvariants(timer, history);
    }

    @Property(tries = 300)
    void catchUpGivesTheSameResult_inOneJumpOrInManySteps(
            @ForAll("plans") PhasePlan plan, @ForAll("jumps") List<Long> steps) {
        PhaseTimer oneJump = new PhaseTimer(plan);
        PhaseTimer manySteps = new PhaseTimer(plan);
        oneJump.start(T0);
        manySteps.start(T0);

        Instant now = T0;
        for (long step : steps) {
            now = now.plusMillis(step);
            manySteps.advanceIfDue(now);
        }
        oneJump.advanceIfDue(now);

        assertThat(oneJump.state()).isEqualTo(manySteps.state());
        assertThat(oneJump.phaseSeq()).isEqualTo(manySteps.phaseSeq());
    }

    private static Optional<TimerTransition> apply(PhaseTimer timer, Op op, Instant now) {
        return switch (op) {
            case Start() -> Optional.of(timer.start(now));
            case Pause() -> Optional.of(timer.pause(now));
            case Resume() -> Optional.of(timer.resume(now));
            case Skip(boolean stale) -> Optional.of(timer.skip(now, timer.phaseSeq() - (stale ? 1 : 0)));
            case Stop() -> Optional.of(timer.stop(now));
            case Reset() -> Optional.of(timer.reset(now));
            case Advance(long ignored) -> Optional.empty();
        };
    }

    private static void assertStateInvariants(PhaseTimer timer) {
        PhasePlan plan = timer.plan();
        switch (timer.state()) {
            case Running running -> {
                assertThat(running.endsAt()).isAfter(running.startedAt());
                assertThat(Duration.between(running.startedAt(), running.endsAt()))
                        .as("a running phase never lasts longer than planned")
                        .isLessThanOrEqualTo(plan.durationOf(running.phase()));
                assertCycleAndPhase(plan, running.phase(), running.cycle());
                assertThat(timer.nextDeadline()).contains(new TimerDeadline(timer.phaseSeq(), running.endsAt()));
            }
            case Paused paused -> {
                assertThat(paused.remaining()).isPositive().isLessThanOrEqualTo(plan.durationOf(paused.phase()));
                assertCycleAndPhase(plan, paused.phase(), paused.cycle());
                assertThat(timer.nextDeadline()).isEmpty();
            }
            case TimerState.Idle idle -> assertThat(timer.nextDeadline()).isEmpty();
            case TimerState.Finished finished ->
                assertThat(timer.nextDeadline()).isEmpty();
        }
    }

    private static void assertCycleAndPhase(PhasePlan plan, Phase phase, int cycle) {
        assertThat(cycle).isPositive();
        plan.targetCycles().ifPresent(target -> assertThat(cycle).isLessThanOrEqualTo(target));
        if (!plan.hasPlanning()) {
            assertThat(phase)
                    .as("without planning the timer is never in PLANNING")
                    .isNotEqualTo(Phase.PLANNING);
        }
    }

    private static void assertHistoryInvariants(PhaseTimer timer, List<TimerTransition> history) {
        TimerState expectedFrom = TimerState.IDLE;
        long expectedSeq = 1;
        Instant previousAt = Instant.MIN;
        for (TimerTransition transition : history) {
            assertThat(transition.from()).as("transitions chain").isEqualTo(expectedFrom);
            assertThat(transition.phaseSeq())
                    .as("phaseSeq grows by one per change")
                    .isEqualTo(expectedSeq);
            assertThat(transition.at()).as("time never goes back").isAfterOrEqualTo(previousAt);
            if (transition.cause() == TransitionCause.DEADLINE && transition.to() instanceof Running next) {
                Running ended = (Running) transition.from();
                assertThat(next.startedAt())
                        .as("no drift: the next phase starts at the previous endsAt")
                        .isEqualTo(ended.endsAt())
                        .isEqualTo(transition.at());
            }
            expectedFrom = transition.to();
            expectedSeq++;
            previousAt = transition.at();
        }
        assertThat(timer.state()).isEqualTo(expectedFrom);
        assertThat(timer.phaseSeq()).isEqualTo(history.size());
    }

    @Provide
    Arbitrary<PhasePlan> plans() {
        return Combinators.combine(
                        Arbitraries.oneOf(
                                Arbitraries.just(0L), Arbitraries.of(30_000L, 60_000L, 90_000L), millis(1_000, 90_000)),
                        millis(1_000, 5_400_000),
                        millis(1_000, 1_800_000),
                        millis(1_000, 3_600_000),
                        Arbitraries.integers().between(1, 8),
                        Arbitraries.integers().between(1, 24).optional())
                .as((plan, focus, shortBreak, longBreak, every, target) -> new PhasePlan(
                        Duration.ofMillis(plan),
                        Duration.ofMillis(focus),
                        Duration.ofMillis(shortBreak),
                        Duration.ofMillis(longBreak),
                        every,
                        target.map(OptionalInt::of).orElse(OptionalInt.empty())));
    }

    @Provide
    Arbitrary<List<Op>> operations() {
        Arbitrary<Op> advance =
                Arbitraries.oneOf(millis(0, 2_000), millis(0, 600_000)).map(Advance::new);
        Arbitrary<Op> command = Arbitraries.oneOf(
                Arbitraries.just(new Start()),
                Arbitraries.just(new Pause()),
                Arbitraries.just(new Resume()),
                Arbitraries.of(true, false).map(Skip::new),
                Arbitraries.just(new Stop()),
                Arbitraries.just(new Reset()));
        return Arbitraries.frequencyOf(Tuple.of(3, command), Tuple.of(2, advance))
                .list()
                .ofMinSize(1)
                .ofMaxSize(60);
    }

    /** At most 10 minutes in total: with phases of at least 1 s, one jump stays below the catch-up cap. */
    @Provide
    Arbitrary<List<Long>> jumps() {
        return millis(0, 20_000).list().ofMinSize(1).ofMaxSize(30);
    }

    private static Arbitrary<Long> millis(long min, long max) {
        return Arbitraries.longs().between(min, max);
    }
}
