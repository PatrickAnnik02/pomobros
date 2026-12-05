package dev.pomobros.room.domain.event;

import dev.pomobros.room.domain.timer.TimerSnapshot;
import dev.pomobros.room.domain.timer.TimerState;

/** The host reset a finished timer ({@code TIMER_RESET}); it can start again from cycle 1. */
public record TimerReset(TimerSnapshot timer) implements TimerEvent {

    public TimerReset {
        TimerStates.require(timer, TimerState.Idle.class, "TimerReset");
    }
}
