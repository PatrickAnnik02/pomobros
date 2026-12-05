package dev.pomobros.room.domain.event;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNoException;

import dev.pomobros.room.domain.timer.Phase;
import dev.pomobros.room.domain.timer.TimerSnapshot;
import dev.pomobros.room.domain.timer.TimerState;
import dev.pomobros.room.domain.timer.TransitionCause;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** Each timer event announces one state; a mismatch is a bug in the mode that builds it. */
class TimerEventsTest {

    private static final Instant T0 = Instant.parse("2026-12-05T10:00:00Z");
    private static final Duration FOCUS = Duration.ofMinutes(25);
    private static final TimerSnapshot RUNNING =
            new TimerSnapshot(new TimerState.Running(Phase.FOCUS, 1, T0, T0.plus(FOCUS)), 1, Optional.of(FOCUS));
    private static final TimerSnapshot PAUSED =
            new TimerSnapshot(new TimerState.Paused(Phase.FOCUS, 1, FOCUS), 2, Optional.of(FOCUS));
    private static final TimerSnapshot IDLE = new TimerSnapshot(TimerState.IDLE, 3, Optional.empty());
    private static final TimerSnapshot FINISHED = new TimerSnapshot(TimerState.FINISHED, 4, Optional.empty());

    @ParameterizedTest
    @EnumSource(
            value = TransitionCause.class,
            names = {"START", "DEADLINE", "SKIP"})
    void phaseChanged_isCausedByStartDeadlineOrSkip(TransitionCause cause) {
        assertThatNoException().isThrownBy(() -> new PhaseChanged(cause, RUNNING));
    }

    @ParameterizedTest
    @EnumSource(
            value = TransitionCause.class,
            names = {"PAUSE", "RESUME", "STOP", "RESET"})
    void phaseChanged_rejectsTheOtherCauses(TransitionCause cause) {
        assertThatIllegalArgumentException().isThrownBy(() -> new PhaseChanged(cause, RUNNING));
    }

    @Test
    void everyEvent_requiresTheStateItAnnounces() {
        assertThatIllegalArgumentException().isThrownBy(() -> new PhaseChanged(TransitionCause.START, PAUSED));
        assertThatIllegalArgumentException().isThrownBy(() -> new TimerPaused(RUNNING));
        assertThatIllegalArgumentException().isThrownBy(() -> new TimerResumed(PAUSED));
        assertThatIllegalArgumentException().isThrownBy(() -> new TimerStopped(FINISHED));
        assertThatIllegalArgumentException().isThrownBy(() -> new TimerFinished(IDLE));
        assertThatIllegalArgumentException().isThrownBy(() -> new TimerReset(RUNNING));

        assertThatNoException().isThrownBy(() -> new TimerPaused(PAUSED));
        assertThatNoException().isThrownBy(() -> new TimerResumed(RUNNING));
        assertThatNoException().isThrownBy(() -> new TimerStopped(IDLE));
        assertThatNoException().isThrownBy(() -> new TimerFinished(FINISHED));
        assertThatNoException().isThrownBy(() -> new TimerReset(IDLE));
    }

    @Test
    void roomEventVersions_startAtOne() {
        assertThatIllegalArgumentException().isThrownBy(() -> new RoomEvent(0, new TimerStopped(IDLE)));
    }
}
