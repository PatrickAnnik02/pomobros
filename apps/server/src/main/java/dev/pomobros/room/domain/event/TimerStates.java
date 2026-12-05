package dev.pomobros.room.domain.event;

import dev.pomobros.room.domain.timer.TimerSnapshot;
import dev.pomobros.room.domain.timer.TimerState;
import java.util.Objects;

/** Checks shared by the {@link TimerEvent} records. */
final class TimerStates {

    private TimerStates() {}

    /** The timer of an event must be in the state the event announces. */
    static void require(TimerSnapshot timer, Class<? extends TimerState> expected, String event) {
        Objects.requireNonNull(timer, "timer");
        if (!expected.isInstance(timer.state())) {
            throw new IllegalArgumentException(event + " needs a " + expected.getSimpleName() + " timer: " + timer);
        }
    }
}
