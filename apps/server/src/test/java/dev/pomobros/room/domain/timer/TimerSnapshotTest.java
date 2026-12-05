package dev.pomobros.room.domain.timer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.pomobros.room.domain.timer.TimerState.Paused;
import dev.pomobros.room.domain.timer.TimerState.Running;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

/** The picture of the timer that events carry: the planned duration only exists for a running or paused phase. */
class TimerSnapshotTest {

    private static final Instant T0 = Instant.parse("2026-12-05T10:00:00Z");
    private static final Duration FOCUS = Duration.ofMinutes(25);

    @Test
    void snapshot_carriesThePlannedDuration_evenAfterAResume() {
        PhaseTimer timer = new PhaseTimer(new PhasePlan(
                Duration.ZERO, FOCUS, Duration.ofMinutes(5), Duration.ofMinutes(15), 4, OptionalInt.empty()));
        assertThat(timer.snapshot()).isEqualTo(new TimerSnapshot(TimerState.IDLE, 0, Optional.empty()));

        timer.start(T0);
        timer.pause(T0.plusSeconds(60));
        assertThat(timer.snapshot().phaseDuration()).hasValue(FOCUS);

        timer.resume(T0.plusSeconds(120));
        TimerSnapshot snapshot = timer.snapshot();
        Running running = (Running) snapshot.state();
        assertThat(snapshot.phaseSeq()).isEqualTo(3);
        assertThat(snapshot.phaseDuration()).hasValue(FOCUS);
        assertThat(Duration.between(running.startedAt(), running.endsAt())).isEqualTo(FOCUS.minusSeconds(60));
    }

    @Test
    void runningOrPausedPhase_needsItsDuration() {
        Running running = new Running(Phase.FOCUS, 1, T0, T0.plus(FOCUS));
        Paused paused = new Paused(Phase.FOCUS, 1, FOCUS);

        assertThatIllegalArgumentException().isThrownBy(() -> new TimerSnapshot(running, 1, Optional.empty()));
        assertThatIllegalArgumentException().isThrownBy(() -> new TimerSnapshot(paused, 2, Optional.empty()));
    }

    @Test
    void idleOrFinishedTimer_hasNoDuration() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new TimerSnapshot(TimerState.IDLE, 0, Optional.of(FOCUS)));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new TimerSnapshot(TimerState.FINISHED, 9, Optional.of(FOCUS)));
    }

    @Test
    void phase_cannotLastOrHaveLeftMoreThanPlanned() {
        Running tooLong = new Running(Phase.FOCUS, 1, T0, T0.plus(FOCUS).plusMillis(1));
        Paused tooMuchLeft = new Paused(Phase.FOCUS, 1, FOCUS.plusMillis(1));

        assertThatIllegalArgumentException().isThrownBy(() -> new TimerSnapshot(tooLong, 1, Optional.of(FOCUS)));
        assertThatIllegalArgumentException().isThrownBy(() -> new TimerSnapshot(tooMuchLeft, 2, Optional.of(FOCUS)));
    }

    @Test
    void phaseSeq_isNotNegative() {
        assertThatIllegalArgumentException().isThrownBy(() -> new TimerSnapshot(TimerState.IDLE, -1, Optional.empty()));
    }
}
