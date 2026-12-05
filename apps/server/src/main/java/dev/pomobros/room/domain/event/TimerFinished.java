package dev.pomobros.room.domain.event;

import dev.pomobros.room.domain.timer.TimerSnapshot;
import dev.pomobros.room.domain.timer.TimerState;

/** The break of the last target cycle ended, by its deadline or by {@code skip} ({@code TIMER_FINISHED}). */
public record TimerFinished(TimerSnapshot timer) implements TimerEvent {

    public TimerFinished {
        TimerStates.require(timer, TimerState.Finished.class, "TimerFinished");
    }
}
