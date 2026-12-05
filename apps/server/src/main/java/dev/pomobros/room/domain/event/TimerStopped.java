package dev.pomobros.room.domain.event;

import dev.pomobros.room.domain.timer.TimerSnapshot;
import dev.pomobros.room.domain.timer.TimerState;

/** The host stopped the timer ({@code TIMER_STOPPED}); the next start begins at cycle 1. */
public record TimerStopped(TimerSnapshot timer) implements TimerEvent {

    public TimerStopped {
        TimerStates.require(timer, TimerState.Idle.class, "TimerStopped");
    }
}
