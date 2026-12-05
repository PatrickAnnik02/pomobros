package dev.pomobros.room.domain.mode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.pomobros.room.domain.RoomSettings;
import dev.pomobros.room.domain.event.DomainEvent;
import dev.pomobros.room.domain.event.PhaseChanged;
import dev.pomobros.room.domain.event.TimerFinished;
import dev.pomobros.room.domain.event.TimerPaused;
import dev.pomobros.room.domain.event.TimerReset;
import dev.pomobros.room.domain.event.TimerResumed;
import dev.pomobros.room.domain.event.TimerStopped;
import dev.pomobros.room.domain.timer.Phase;
import dev.pomobros.room.domain.timer.PhaseTimer;
import dev.pomobros.room.domain.timer.TimerSnapshot;
import dev.pomobros.room.domain.timer.TimerState;
import dev.pomobros.room.domain.timer.TimerState.Paused;
import dev.pomobros.room.domain.timer.TimerState.Running;
import dev.pomobros.room.domain.timer.TransitionCause;
import dev.pomobros.shared.error.DomainException;
import dev.pomobros.shared.error.ErrorCode;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Synchronous mode of phase 1 (SPEC §3.3, §3.4): which event each timer change produces, and the strict-mode rejections
 * the timer itself does not know.
 */
class SynchronousModeTest {

    private static final Instant T0 = Instant.parse("2026-12-05T10:00:00Z");
    private static final Duration PLANNING = Duration.ofSeconds(60);
    private static final Duration FOCUS = Duration.ofMinutes(25);
    private static final Duration SHORT_BREAK = Duration.ofMinutes(5);
    private static final Duration LONG_BREAK = Duration.ofMinutes(15);

    private static RoomSettings settings(boolean withPlanning, boolean strict, OptionalInt targetCycles) {
        return new RoomSettings(
                withPlanning ? PLANNING : Duration.ZERO,
                FOCUS,
                SHORT_BREAK,
                LONG_BREAK,
                4,
                targetCycles,
                strict,
                Optional.empty());
    }

    /** A mode with its settings, used as the context of every command. */
    private record Fixture(SynchronousMode mode, RoomSettings settings) {

        static Fixture of(RoomSettings settings) {
            return new Fixture(new SynchronousMode(settings), settings);
        }

        DomainEvent send(TimerCommand command, Instant now) {
            List<DomainEvent> events = mode.handle(command, new ModeContext(settings, now));
            assertThat(events).hasSize(1);
            return events.getFirst();
        }

        TimerSnapshot timer() {
            return mode.timer();
        }

        Phase phase() {
            return ((Running) timer().state()).phase();
        }
    }

    private static Fixture relaxed() {
        return Fixture.of(settings(true, false, OptionalInt.empty()));
    }

    private static Fixture strict(boolean withPlanning) {
        return Fixture.of(settings(withPlanning, true, OptionalInt.empty()));
    }

    private static void assertRejected(ThrowingCallable command, ErrorCode code) {
        assertThatThrownBy(command)
                .isInstanceOfSatisfying(
                        DomainException.class, e -> assertThat(e.code()).isEqualTo(code));
    }

    @Nested
    class Events {

        @Test
        void start_isAPhaseChange_withThePlannedDuration() {
            Fixture f = relaxed();

            DomainEvent event = f.send(new TimerCommand.Start(), T0);

            assertThat(event).isEqualTo(new PhaseChanged(TransitionCause.START, f.timer()));
            assertThat(f.timer())
                    .isEqualTo(new TimerSnapshot(
                            new Running(Phase.PLANNING, 1, T0, T0.plus(PLANNING)), 1, Optional.of(PLANNING)));
        }

        @Test
        void startWithoutPlanning_entersFocus() {
            Fixture f = Fixture.of(settings(false, false, OptionalInt.empty()));

            f.send(new TimerCommand.Start(), T0);

            assertThat(f.phase()).isEqualTo(Phase.FOCUS);
            assertThat(f.timer().phaseDuration()).hasValue(FOCUS);
        }

        @Test
        void pauseAndResume_carryTheResultingTimer() {
            Fixture f = relaxed();
            f.send(new TimerCommand.Start(), T0);

            DomainEvent paused = f.send(new TimerCommand.Pause(), T0.plusSeconds(20));
            assertThat(paused).isEqualTo(new TimerPaused(f.timer()));
            assertThat(f.timer().state()).isEqualTo(new Paused(Phase.PLANNING, 1, Duration.ofSeconds(40)));
            assertThat(f.timer().phaseDuration()).hasValue(PLANNING);

            DomainEvent resumed = f.send(new TimerCommand.Resume(), T0.plusSeconds(100));
            assertThat(resumed).isEqualTo(new TimerResumed(f.timer()));
            assertThat(f.timer().state())
                    .isEqualTo(new Running(Phase.PLANNING, 1, T0.plusSeconds(100), T0.plusSeconds(140)));
        }

        @Test
        void stop_returnsToIdle() {
            Fixture f = relaxed();
            f.send(new TimerCommand.Start(), T0);

            assertThat(f.send(new TimerCommand.Stop(), T0.plusSeconds(5))).isInstanceOf(TimerStopped.class);
            assertThat(f.timer().state()).isEqualTo(TimerState.IDLE);
            assertThat(f.timer().phaseDuration()).isEmpty();
        }

        @Test
        void skip_isAPhaseChange() {
            Fixture f = relaxed();
            f.send(new TimerCommand.Start(), T0);

            DomainEvent event = f.send(new TimerCommand.Skip(1), T0.plusSeconds(5));

            assertThat(event).isEqualTo(new PhaseChanged(TransitionCause.SKIP, f.timer()));
            assertThat(f.phase()).isEqualTo(Phase.FOCUS);
        }

        @Test
        void skippingTheLastBreak_finishesTheTimer_andReportsTimerFinished() {
            Fixture f = Fixture.of(settings(false, false, OptionalInt.of(1)));
            f.send(new TimerCommand.Start(), T0);
            f.send(new TimerCommand.Skip(1), T0.plusSeconds(1)); // focus -> short break

            DomainEvent event = f.send(new TimerCommand.Skip(2), T0.plusSeconds(2));

            assertThat(event).isEqualTo(new TimerFinished(f.timer()));
            assertThat(f.timer().state()).isEqualTo(TimerState.FINISHED);
        }

        @Test
        void reset_ofAFinishedTimer_isReportedAsTimerReset() {
            Fixture f = Fixture.of(settings(false, false, OptionalInt.of(1)));
            f.send(new TimerCommand.Start(), T0);
            f.mode().advanceIfDue(T0.plus(FOCUS).plus(SHORT_BREAK));

            DomainEvent event = f.send(new TimerCommand.Reset(), T0.plus(Duration.ofHours(1)));

            assertThat(event).isEqualTo(new TimerReset(f.timer()));
            assertThat(f.timer().state()).isEqualTo(TimerState.IDLE);
        }

        @Test
        void invalidCommands_areRejectedByTheTimer() {
            Fixture f = relaxed();

            assertRejected(() -> f.send(new TimerCommand.Pause(), T0), ErrorCode.INVALID_TRANSITION);
            assertRejected(() -> f.send(new TimerCommand.Reset(), T0), ErrorCode.INVALID_TRANSITION);
            assertThat(f.timer().phaseSeq()).isZero();
        }
    }

    @Nested
    class Deadlines {

        @Test
        void nothingDue_emitsNothing() {
            Fixture f = relaxed();
            assertThat(f.mode().advanceIfDue(T0)).isEmpty();

            f.send(new TimerCommand.Start(), T0);
            assertThat(f.mode().isDue(T0.plus(PLANNING).minusMillis(1))).isFalse();
            assertThat(f.mode().advanceIfDue(T0.plus(PLANNING).minusMillis(1))).isEmpty();
        }

        @Test
        void endOfPhase_isAPhaseChangeCausedByTheDeadline_startingAtThePreviousEnd() {
            Fixture f = relaxed();
            f.send(new TimerCommand.Start(), T0);
            Instant planningEnd = T0.plus(PLANNING);
            assertThat(f.mode().nextDeadline()).hasValue(planningEnd);
            assertThat(f.mode().isDue(planningEnd)).isTrue();

            List<DomainEvent> events = f.mode().advanceIfDue(planningEnd.plusMillis(250));

            assertThat(events).containsExactly(new PhaseChanged(TransitionCause.DEADLINE, f.timer()));
            assertThat(f.timer().state()).isEqualTo(new Running(Phase.FOCUS, 1, planningEnd, planningEnd.plus(FOCUS)));
        }

        @Test
        void catchUpOverSeveralPhases_isReportedAsOneEventWithTheFinalPhase() {
            Fixture f = relaxed();
            f.send(new TimerCommand.Start(), T0);
            // planning + focus + short break of cycle 1, then 10 s into the planning of cycle 2.
            Instant later = T0.plus(PLANNING).plus(FOCUS).plus(SHORT_BREAK).plusSeconds(10);

            List<DomainEvent> events = f.mode().advanceIfDue(later);

            assertThat(events)
                    .singleElement()
                    .isInstanceOfSatisfying(
                            PhaseChanged.class, e -> assertThat(e.timer()).isEqualTo(f.timer()));
            assertThat(f.timer().phaseSeq()).isEqualTo(4);
            assertThat(((Running) f.timer().state()).cycle()).isEqualTo(2);
            assertThat(f.phase()).isEqualTo(Phase.PLANNING);
        }

        @Test
        void catchUpThatEndsTheLastCycle_isReportedAsTimerFinished() {
            Fixture f = Fixture.of(settings(true, false, OptionalInt.of(2)));
            f.send(new TimerCommand.Start(), T0);

            List<DomainEvent> events = f.mode().advanceIfDue(T0.plus(Duration.ofDays(1)));

            assertThat(events).containsExactly(new TimerFinished(f.timer()));
            assertThat(f.mode().nextDeadline()).isEmpty();
        }

        @Test
        void catchUpLongerThanTheTimerBound_leavesNothingDue() {
            RoomSettings shortest = new RoomSettings(
                    Duration.ZERO,
                    Duration.ofSeconds(1),
                    Duration.ofSeconds(1),
                    Duration.ofSeconds(1),
                    2,
                    OptionalInt.empty(),
                    false,
                    Optional.empty());
            Fixture f = Fixture.of(shortest);
            f.send(new TimerCommand.Start(), T0);
            Instant later = T0.plusSeconds(3 * PhaseTimer.MAX_CATCH_UP_TRANSITIONS);

            List<DomainEvent> events = f.mode().advanceIfDue(later);

            assertThat(events).hasSize(1);
            assertThat(f.mode().isDue(later)).isFalse();
            assertThat(f.timer().phaseSeq()).isEqualTo(1 + 3L * PhaseTimer.MAX_CATCH_UP_TRANSITIONS);
        }
    }

    @Nested
    class StrictMode {

        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        void pauseDuringStrictFocus_isRejected(boolean withPlanning) {
            Fixture f = strict(withPlanning);
            f.send(new TimerCommand.Start(), T0);
            if (withPlanning) {
                f.send(new TimerCommand.Skip(1), T0);
            }
            TimerSnapshot before = f.timer();
            assertThat(f.phase()).isEqualTo(Phase.FOCUS);

            assertRejected(
                    () -> f.send(new TimerCommand.Pause(), T0.plusSeconds(1)), ErrorCode.NOT_ALLOWED_IN_STRICT_FOCUS);
            assertThat(f.timer()).isEqualTo(before);
        }

        @ParameterizedTest
        @ValueSource(booleans = {true, false})
        void skipDuringStrictFocus_isRejected(boolean withPlanning) {
            Fixture f = strict(withPlanning);
            f.send(new TimerCommand.Start(), T0);
            if (withPlanning) {
                f.send(new TimerCommand.Skip(1), T0);
            }
            TimerSnapshot before = f.timer();

            assertRejected(
                    () -> f.send(new TimerCommand.Skip(before.phaseSeq()), T0.plusSeconds(1)),
                    ErrorCode.NOT_ALLOWED_IN_STRICT_FOCUS);
            assertThat(f.timer()).isEqualTo(before);
        }

        @Test
        void staleSkipDuringStrictFocus_isReportedAsStale() {
            Fixture f = strict(true);
            f.send(new TimerCommand.Start(), T0);
            f.mode().advanceIfDue(T0.plus(PLANNING)); // planning ended: the host's skip of it arrives late

            assertRejected(() -> f.send(new TimerCommand.Skip(1), T0.plus(PLANNING)), ErrorCode.STALE_PHASE);
        }

        @Test
        void strictRoom_allowsPauseAndSkip_duringPlanningAndBreaks() {
            Fixture f = strict(true);
            f.send(new TimerCommand.Start(), T0);

            f.send(new TimerCommand.Pause(), T0.plusSeconds(1));
            f.send(new TimerCommand.Resume(), T0.plusSeconds(2));
            f.send(new TimerCommand.Skip(3), T0.plusSeconds(3)); // planning -> focus
            Instant focusEnd = T0.plusSeconds(3).plus(FOCUS);
            f.mode().advanceIfDue(focusEnd);
            assertThat(f.phase()).isEqualTo(Phase.SHORT_BREAK);

            f.send(new TimerCommand.Pause(), focusEnd.plusSeconds(1));
            f.send(new TimerCommand.Resume(), focusEnd.plusSeconds(2));
            f.send(new TimerCommand.Skip(f.timer().phaseSeq()), focusEnd.plusSeconds(3));

            assertThat(f.phase()).isEqualTo(Phase.PLANNING);
        }

        @Test
        void strictRoom_allowsStopDuringFocus() {
            // The Domino on stop during a strict focus comes in phase 2; the stop itself is always allowed.
            Fixture f = strict(false);
            f.send(new TimerCommand.Start(), T0);

            assertThat(f.send(new TimerCommand.Stop(), T0.plusSeconds(1))).isInstanceOf(TimerStopped.class);
        }

        @Test
        void relaxedRoom_allowsPauseAndSkip_duringFocus() {
            Fixture f = Fixture.of(settings(false, false, OptionalInt.empty()));
            f.send(new TimerCommand.Start(), T0);

            f.send(new TimerCommand.Pause(), T0.plusSeconds(1));
            f.send(new TimerCommand.Resume(), T0.plusSeconds(2));
            f.send(new TimerCommand.Skip(3), T0.plusSeconds(3));

            assertThat(f.phase()).isEqualTo(Phase.SHORT_BREAK);
        }
    }

    @Test
    void everyTimerCommand_isReservedToTheHost() {
        List<TimerCommand> commands = List.of(
                new TimerCommand.Start(),
                new TimerCommand.Pause(),
                new TimerCommand.Resume(),
                new TimerCommand.Skip(0),
                new TimerCommand.Stop(),
                new TimerCommand.Reset());

        assertThat(commands).allMatch(ModeCommand::requiresHost);
    }
}
