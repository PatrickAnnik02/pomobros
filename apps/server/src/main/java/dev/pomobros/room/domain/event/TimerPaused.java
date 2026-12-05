package dev.pomobros.room.domain.event;

import dev.pomobros.room.domain.timer.TimerSnapshot;
import dev.pomobros.room.domain.timer.TimerState;

/** The host paused the running phase ({@code TIMER_PAUSED}). */
public record TimerPaused(TimerSnapshot timer) implements TimerEvent {

    public TimerPaused {
        TimerStates.require(timer, TimerState.Paused.class, "TimerPaused");
    }
}
