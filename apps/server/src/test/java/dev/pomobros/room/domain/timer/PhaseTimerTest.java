package dev.pomobros.room.domain.timer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.pomobros.room.domain.timer.TimerState.Paused;
import dev.pomobros.room.domain.timer.TimerState.Running;
import dev.pomobros.shared.error.DomainException;
import dev.pomobros.shared.error.ErrorCode;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.OptionalInt;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * One test per row of the transition table of SPEC §3.3, with and without {@code PLANNING}. The strict-mode rows
 * ({@code NOT_ALLOWED_IN_STRICT_FOCUS}, Domino on stop) belong to the synchronous mode, not to the timer.
 */
class PhaseTimerTest {

    private static final Instant T0 = Instant.parse("2026-12-05T10:00:00Z");
    private static final Duration PLANNING = Duration.ofSeconds(60);
    private static final Duration FOCUS = Duration.ofMinutes(25);
    private static final Duration SHORT_BREAK = Duration.ofMinutes(5);
    private static final Duration LONG_BREAK = Duration.ofMinutes(15);

    private static PhasePlan plan(boolean withPlanning, OptionalInt targetCycles) {
        return new PhasePlan(withPlanning ? PLANNING : Duration.ZERO, FOCUS, SHORT_BREAK, LONG_BREAK, 4, targetCycles);
    }

    private static PhaseTimer timerWithPlanning() {
        return new PhaseTimer(plan(true, OptionalInt.empty()));
    }

    private static PhaseTimer timerWithoutPlanning() {
        return new PhaseTimer(plan(false, OptionalInt.empty()));
    }

    private static Running running(PhaseTimer timer) {
        assertThat(timer.state()).isInstanceOf(Running.class);
        return (Running) timer.state();
    }

    private static void assertRejected(ThrowingCallable command, ErrorCode code) {
        assertThatThrownBy(command)
                .isInstanceOfSatisfying(
                        DomainException.class, e -> assertThat(e.code()).isEqualTo(code));
    }

    @Nested
    class Start {

        @Test
        void startFromIdle_withPlanning_entersPlanningOfCycleOne() {
            PhaseTimer timer = timerWithPlanning();

            TimerTransition transition = timer.start(T0);

            Running expected = new Running(Phase.PLANNING, 1, T0, T0.plus(PLANNING));
            assertThat(timer.state()).isEqualTo(expected);
            assertThat(transition)
                    .isEqualTo(new TimerTransition(TimerState.IDLE, expected, TransitionCause.START, T0, 1));
            assertThat(timer.nextDeadline()).contains(new TimerDeadline(1, T0.plus(PLANNING)));
        }

        @Test
        void startFromIdle_withoutPlanning_entersFocusOfCycleOne() {
            PhaseTimer timer = timerWithoutPlanning();

            timer.start(T0);

            assertThat(timer.state()).isEqualTo(new Running(Phase.FOCUS, 1, T0, T0.plus(FOCUS)));
        }

        @Test
        void start_truncatesTheInstantToMilliseconds() {
            PhaseTimer timer = timerWithPlanning();

            timer.start(T0.plusNanos(1_234_567));

            assertThat(running(timer).startedAt()).isEqualTo(T0.plusMillis(1));
        }
    }

    @Nested
    class Deadlines {

        @Test
        void planningDeadline_entersFocusOfTheSameCycle_atThePreviousEndsAt() {
            PhaseTimer timer = timerWithPlanning();
            timer.start(T0);
            Instant planningEnd = T0.plus(PLANNING);

            List<TimerTransition> transitions = timer.advanceIfDue(planningEnd);

            assertThat(transitions).singleElement().satisfies(t -> {
                assertThat(t.cause()).isEqualTo(TransitionCause.DEADLINE);
                assertThat(t.at()).isEqualTo(planningEnd);
            });
            assertThat(timer.state()).isEqualTo(new Running(Phase.FOCUS, 1, planningEnd, planningEnd.plus(FOCUS)));
        }

        @Test
        void focusDeadline_entersShortBreak_whenTheCycleIsNotAMultipleOfLongBreakEvery() {
            PhaseTimer timer = timerWithoutPlanning();
            timer.start(T0);

            timer.advanceIfDue(T0.plus(FOCUS));

            assertThat(running(timer).phase()).isEqualTo(Phase.SHORT_BREAK);
            assertThat(running(timer).cycle()).isEqualTo(1);
        }

        @Test
        void focusDeadline_entersLongBreak_whenTheCycleIsAMultipleOfLongBreakEvery() {
            PhaseTimer timer = timerWithoutPlanning();
            timer.start(T0);
            Duration threeCycles = FOCUS.plus(SHORT_BREAK).multipliedBy(3);

            timer.advanceIfDue(T0.plus(threeCycles).plus(FOCUS));

            assertThat(running(timer).phase()).isEqualTo(Phase.LONG_BREAK);
            assertThat(running(timer).cycle()).isEqualTo(4);
        }

        @Test
        void breakDeadline_withPlanning_entersPlanningOfTheNextCycle() {
            PhaseTimer timer = timerWithPlanning();
            timer.start(T0);

            timer.advanceIfDue(T0.plus(PLANNING).plus(FOCUS).plus(SHORT_BREAK));

            assertThat(running(timer).phase()).isEqualTo(Phase.PLANNING);
            assertThat(running(timer).cycle()).isEqualTo(2);
        }

        @Test
        void breakDeadline_withoutPlanning_entersFocusOfTheNextCycle() {
            PhaseTimer timer = timerWithoutPlanning();
            timer.start(T0);

            timer.advanceIfDue(T0.plus(FOCUS).plus(SHORT_BREAK));

            assertThat(running(timer).phase()).isEqualTo(Phase.FOCUS);
            assertThat(running(timer).cycle()).isEqualTo(2);
        }

        @Test
        void breakDeadlineOfTheLastTargetCycle_finishesTheTimer() {
            PhaseTimer timer = new PhaseTimer(plan(false, OptionalInt.of(1)));
            timer.start(T0);
            timer.advanceIfDue(T0.plus(FOCUS));

            List<TimerTransition> transitions =
                    timer.advanceIfDue(T0.plus(FOCUS).plus(SHORT_BREAK));

            assertThat(transitions).singleElement().satisfies(t -> {
                assertThat(t.to()).isEqualTo(TimerState.FINISHED);
                assertThat(t.cause()).isEqualTo(TransitionCause.DEADLINE);
            });
            assertThat(timer.nextDeadline()).isEmpty();
        }

        @Test
        void advanceIfDue_beforeTheDeadline_changesNothing() {
            PhaseTimer timer = timerWithPlanning();
            timer.start(T0);

            assertThat(timer.advanceIfDue(T0.plus(PLANNING).minusMillis(1))).isEmpty();
            assertThat(timer.phaseSeq()).isEqualTo(1);
        }

        @Test
        void lateDeadline_doesNotDrift_theNextPhaseStartsAtThePreviousEndsAt() {
            PhaseTimer timer = timerWithPlanning();
            timer.start(T0);
            Instant planningEnd = T0.plus(PLANNING);

            timer.advanceIfDue(planningEnd.plusMillis(250));

            assertThat(running(timer).startedAt()).isEqualTo(planningEnd);
            assertThat(running(timer).endsAt()).isEqualTo(planningEnd.plus(FOCUS));
        }

        @Test
        void catchUp_appliesEveryMissedPhaseInOrder() {
            PhaseTimer timer = timerWithPlanning();
            timer.start(T0);
            Instant secondCycle = T0.plus(PLANNING).plus(FOCUS).plus(SHORT_BREAK);

            List<TimerTransition> transitions = timer.advanceIfDue(secondCycle.plusSeconds(1));

            assertThat(transitions)
                    .extracting(t -> ((Running) t.to()).phase())
                    .containsExactly(Phase.FOCUS, Phase.SHORT_BREAK, Phase.PLANNING);
            assertThat(transitions).extracting(TimerTransition::phaseSeq).containsExactly(2L, 3L, 4L);
            assertThat(running(timer))
                    .isEqualTo(new Running(Phase.PLANNING, 2, secondCycle, secondCycle.plus(PLANNING)));
        }

        @Test
        void catchUp_stopsWhenTheTimerFinishes() {
            PhaseTimer timer = new PhaseTimer(plan(true, OptionalInt.of(2)));
            timer.start(T0);

            List<TimerTransition> transitions = timer.advanceIfDue(T0.plus(Duration.ofDays(1)));

            assertThat(transitions)
                    .extracting(t -> t.to() instanceof Running r ? r.phase() + " " + r.cycle() : "FINISHED")
                    .containsExactly("FOCUS 1", "SHORT_BREAK 1", "PLANNING 2", "FOCUS 2", "SHORT_BREAK 2", "FINISHED");
            assertThat(timer.state()).isEqualTo(TimerState.FINISHED);
        }

        @Test
        void catchUp_isBounded_andTheNextCallContinuesWhereItStopped() {
            Duration oneMilli = Duration.ofMillis(1);
            PhaseTimer timer =
                    new PhaseTimer(new PhasePlan(Duration.ZERO, oneMilli, oneMilli, oneMilli, 4, OptionalInt.empty()));
            timer.start(T0);
            Instant farAhead = T0.plusSeconds(10);

            List<TimerTransition> first = timer.advanceIfDue(farAhead);
            List<TimerTransition> second = timer.advanceIfDue(farAhead);

            assertThat(first).hasSize(PhaseTimer.MAX_CATCH_UP_TRANSITIONS);
            assertThat(second.getFirst().at()).isEqualTo(first.getLast().at().plus(oneMilli));
        }
    }

    @Nested
    class Skip {

        @Test
        void skipPlanning_entersFocusNow() {
            PhaseTimer timer = timerWithPlanning();
            timer.start(T0);
            Instant now = T0.plusSeconds(20);

            TimerTransition transition = timer.skip(now, timer.phaseSeq());

            assertThat(transition.cause()).isEqualTo(TransitionCause.SKIP);
            assertThat(timer.state()).isEqualTo(new Running(Phase.FOCUS, 1, now, now.plus(FOCUS)));
        }

        @Test
        void skipFocus_entersTheBreakNow() {
            PhaseTimer timer = timerWithoutPlanning();
            timer.start(T0);
            Instant now = T0.plus(Duration.ofMinutes(10));

            timer.skip(now, timer.phaseSeq());

            assertThat(timer.state()).isEqualTo(new Running(Phase.SHORT_BREAK, 1, now, now.plus(SHORT_BREAK)));
        }

        @Test
        void skipBreak_entersTheNextCycleNow() {
            PhaseTimer timer = timerWithPlanning();
            timer.start(T0);
            timer.advanceIfDue(T0.plus(PLANNING).plus(FOCUS));
            Instant now = T0.plus(PLANNING).plus(FOCUS).plusSeconds(30);

            timer.skip(now, timer.phaseSeq());

            assertThat(timer.state()).isEqualTo(new Running(Phase.PLANNING, 2, now, now.plus(PLANNING)));
        }

        @Test
        void skipTheBreakOfTheLastTargetCycle_finishesTheTimer() {
            PhaseTimer timer = new PhaseTimer(plan(false, OptionalInt.of(1)));
            timer.start(T0);
            timer.advanceIfDue(T0.plus(FOCUS));

            TimerTransition transition = timer.skip(T0.plus(FOCUS).plusSeconds(10), timer.phaseSeq());

            assertThat(transition.to()).isEqualTo(TimerState.FINISHED);
            assertThat(transition.cause()).isEqualTo(TransitionCause.SKIP);
        }

        @Test
        void skipWithAStalePhaseSeq_isRejected_andChangesNothing() {
            PhaseTimer timer = timerWithPlanning();
            timer.start(T0);
            long seenByClient = timer.phaseSeq();
            timer.advanceIfDue(T0.plus(PLANNING));
            TimerState before = timer.state();

            assertRejected(() -> timer.skip(T0.plus(PLANNING).plusSeconds(1), seenByClient), ErrorCode.STALE_PHASE);
            assertThat(timer.state()).isEqualTo(before);
        }
    }

    @Nested
    class PauseAndResume {

        @Test
        void pause_keepsTheRemainingTime_andRemovesTheDeadline() {
            PhaseTimer timer = timerWithoutPlanning();
            timer.start(T0);

            TimerTransition transition = timer.pause(T0.plus(Duration.ofMinutes(10)));

            assertThat(timer.state()).isEqualTo(new Paused(Phase.FOCUS, 1, Duration.ofMinutes(15)));
            assertThat(transition.cause()).isEqualTo(TransitionCause.PAUSE);
            assertThat(timer.nextDeadline()).isEmpty();
        }

        @Test
        void pause_isAllowedInPlanningAndBreaks() {
            PhaseTimer timer = timerWithPlanning();
            timer.start(T0);
            timer.pause(T0.plusSeconds(10));
            assertThat(timer.state()).isEqualTo(new Paused(Phase.PLANNING, 1, Duration.ofSeconds(50)));

            timer.resume(T0.plusSeconds(20));
            timer.advanceIfDue(T0.plusSeconds(70).plus(FOCUS));
            timer.pause(T0.plusSeconds(70).plus(FOCUS).plusSeconds(60));
            assertThat(timer.state()).isEqualTo(new Paused(Phase.SHORT_BREAK, 1, Duration.ofMinutes(4)));
        }

        @Test
        void resume_restartsFromNow_withTheRemainingTime() {
            PhaseTimer timer = timerWithoutPlanning();
            timer.start(T0);
            timer.pause(T0.plus(Duration.ofMinutes(10)));
            Instant later = T0.plus(Duration.ofHours(1));

            TimerTransition transition = timer.resume(later);

            assertThat(timer.state()).isEqualTo(new Running(Phase.FOCUS, 1, later, later.plus(Duration.ofMinutes(15))));
            assertThat(transition.cause()).isEqualTo(TransitionCause.RESUME);
        }

        @Test
        void pause_whenTheClockWentBack_neverMakesThePhaseLongerThanPlanned() {
            PhaseTimer timer = timerWithoutPlanning();
            timer.start(T0);

            timer.pause(T0.minusSeconds(5));

            assertThat(timer.state()).isEqualTo(new Paused(Phase.FOCUS, 1, FOCUS));
        }

        @Test
        void deadlineOfThePausedPhase_isHarmless() {
            PhaseTimer timer = timerWithoutPlanning();
            timer.start(T0);
            TimerDeadline scheduled = timer.nextDeadline().orElseThrow();
            timer.pause(T0.plus(Duration.ofMinutes(10)));

            assertThat(timer.advanceIfDue(scheduled.at())).isEmpty();
            assertThat(scheduled.phaseSeq()).isLessThan(timer.phaseSeq());
        }
    }

    @Nested
    class StopAndReset {

        @Test
        void stopFromRunning_returnsToIdle_andTheNextStartBeginsAtCycleOne() {
            PhaseTimer timer = timerWithoutPlanning();
            timer.start(T0);
            timer.advanceIfDue(T0.plus(FOCUS).plus(SHORT_BREAK));
            Instant now = T0.plus(FOCUS).plus(SHORT_BREAK).plusSeconds(30);

            TimerTransition transition = timer.stop(now);
            timer.start(now.plusSeconds(1));

            assertThat(transition.to()).isEqualTo(TimerState.IDLE);
            assertThat(transition.cause()).isEqualTo(TransitionCause.STOP);
            assertThat(running(timer).cycle()).isEqualTo(1);
        }

        @Test
        void stopFromPaused_returnsToIdle() {
            PhaseTimer timer = timerWithPlanning();
            timer.start(T0);
            timer.pause(T0.plusSeconds(5));

            timer.stop(T0.plusSeconds(6));

            assertThat(timer.state()).isEqualTo(TimerState.IDLE);
        }

        @Test
        void resetFromFinished_returnsToIdle() {
            PhaseTimer timer = new PhaseTimer(plan(false, OptionalInt.of(1)));
            timer.start(T0);
            timer.advanceIfDue(T0.plus(Duration.ofDays(1)));

            TimerTransition transition = timer.reset(T0.plus(Duration.ofDays(1)));

            assertThat(transition.to()).isEqualTo(TimerState.IDLE);
            assertThat(transition.cause()).isEqualTo(TransitionCause.RESET);
        }
    }

    @Nested
    class Rejections {

        enum State {
            IDLE,
            RUNNING,
            PAUSED,
            FINISHED
        }

        enum Command {
            START,
            PAUSE,
            RESUME,
            SKIP,
            STOP,
            RESET
        }

        private static final Instant NOW = T0.plusSeconds(10);

        static PhaseTimer timerIn(State state) {
            PhaseTimer timer = new PhaseTimer(plan(true, OptionalInt.of(1)));
            switch (state) {
                case IDLE -> {}
                case RUNNING -> timer.start(T0);
                case PAUSED -> {
                    timer.start(T0);
                    timer.pause(T0.plusSeconds(5));
                }
                case FINISHED -> {
                    timer.start(Instant.EPOCH);
                    timer.advanceIfDue(T0);
                }
            }
            return timer;
        }

        static Consumer<PhaseTimer> run(Command command) {
            return switch (command) {
                case START -> timer -> timer.start(NOW);
                case PAUSE -> timer -> timer.pause(NOW);
                case RESUME -> timer -> timer.resume(NOW);
                case SKIP -> timer -> timer.skip(NOW, timer.phaseSeq());
                case STOP -> timer -> timer.stop(NOW);
                case RESET -> timer -> timer.reset(NOW);
            };
        }

        static boolean isListed(State state, Command command) {
            return switch (state) {
                case IDLE -> command == Command.START;
                case RUNNING -> command == Command.PAUSE || command == Command.SKIP || command == Command.STOP;
                case PAUSED -> command == Command.RESUME || command == Command.STOP;
                case FINISHED -> command == Command.RESET;
            };
        }

        static Stream<Arguments> unlistedCommands() {
            return Stream.of(State.values())
                    .flatMap(state -> Stream.of(Command.values())
                            .filter(command -> !isListed(state, command))
                            .map(command -> Arguments.of(state, command)));
        }

        @ParameterizedTest(name = "{1} in {0}")
        @MethodSource("unlistedCommands")
        void commandNotListedForTheState_isRejectedAsInvalidTransition_andChangesNothing(State state, Command command) {
            PhaseTimer timer = timerIn(state);
            TimerState before = timer.state();
            long phaseSeqBefore = timer.phaseSeq();

            assertRejected(() -> run(command).accept(timer), ErrorCode.INVALID_TRANSITION);
            assertThat(timer.state()).isEqualTo(before);
            assertThat(timer.phaseSeq()).isEqualTo(phaseSeqBefore);
        }

        @Test
        void command_whileADeadlineIsDue_failsFast() {
            PhaseTimer timer = timerWithPlanning();
            timer.start(T0);

            assertThatIllegalStateException().isThrownBy(() -> timer.pause(T0.plus(PLANNING)));
            assertThat(timer.state()).isInstanceOf(Running.class);
        }
    }

    @Nested
    class PhaseSequence {

        @Test
        void phaseSeq_increasesWithEveryChangeOfState() {
            PhaseTimer timer = timerWithPlanning();

            List<Long> seqs = List.of(
                    timer.start(T0).phaseSeq(),
                    timer.pause(T0.plusSeconds(1)).phaseSeq(),
                    timer.resume(T0.plusSeconds(2)).phaseSeq(),
                    timer.skip(T0.plusSeconds(3), timer.phaseSeq()).phaseSeq(),
                    timer.stop(T0.plusSeconds(4)).phaseSeq());

            assertThat(seqs).containsExactly(1L, 2L, 3L, 4L, 5L);
            assertThat(timer.phaseSeq()).isEqualTo(5);
        }
    }

    @Nested
    class ChangePlan {

        @Test
        void changePlanWhileIdle_appliesFromTheNextStart() {
            PhaseTimer timer = timerWithPlanning();

            timer.changePlan(plan(false, OptionalInt.empty()));
            timer.start(T0);

            assertThat(running(timer).phase()).isEqualTo(Phase.FOCUS);
            assertThat(timer.phaseSeq()).isEqualTo(1);
        }

        @Test
        void changePlanWhileRunningPausedOrFinished_isRejected() {
            for (Rejections.State state :
                    List.of(Rejections.State.RUNNING, Rejections.State.PAUSED, Rejections.State.FINISHED)) {
                PhaseTimer timer = Rejections.timerIn(state);

                assertRejected(() -> timer.changePlan(plan(false, OptionalInt.empty())), ErrorCode.TIMER_MUST_BE_IDLE);
            }
        }
    }
}
