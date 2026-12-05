package dev.pomobros.room.domain.event;

import dev.pomobros.room.domain.timer.TimerSnapshot;
import dev.pomobros.room.domain.timer.TimerState;

/** The host resumed a paused phase ({@code TIMER_RESUMED}); it ends after what was left of it. */
public record TimerResumed(TimerSnapshot timer) implements TimerEvent {

    public TimerResumed {
        TimerStates.require(timer, TimerState.Running.class, "TimerResumed");
    }
}
