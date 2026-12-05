package dev.pomobros.room.domain.timer;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.pomobros.room.domain.timer.TimerState.Paused;
import dev.pomobros.room.domain.timer.TimerState.Running;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class TimerStateTest {

    private static final Instant T0 = Instant.parse("2026-12-05T10:00:00Z");

    @Test
    void runningPhaseMustEndAfterItStarts() {
        assertThatIllegalArgumentException().isThrownBy(() -> new Running(Phase.FOCUS, 1, T0, T0));
        assertThatIllegalArgumentException().isThrownBy(() -> new Running(Phase.FOCUS, 1, T0, T0.minusMillis(1)));
    }

    @Test
    void pausedPhaseMustHaveTimeLeft() {
        assertThatIllegalArgumentException().isThrownBy(() -> new Paused(Phase.FOCUS, 1, Duration.ZERO));
        assertThatIllegalArgumentException().isThrownBy(() -> new Paused(Phase.FOCUS, 1, Duration.ofMillis(-1)));
    }

    @Test
    void cyclesAreNumberedFromOne() {
        assertThatIllegalArgumentException().isThrownBy(() -> new Running(Phase.FOCUS, 0, T0, T0.plusSeconds(1)));
        assertThatIllegalArgumentException().isThrownBy(() -> new Paused(Phase.FOCUS, 0, Duration.ofSeconds(1)));
    }
}
