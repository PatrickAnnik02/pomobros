package dev.pomobros.room.domain.mode;

import dev.pomobros.room.domain.timer.TimerSnapshot;
import java.util.Objects;

/** State of the synchronous mode: the timer shared by the room. */
public record SynchronousModeSnapshot(TimerSnapshot timer) implements ModeSnapshot {

    public SynchronousModeSnapshot {
        Objects.requireNonNull(timer, "timer");
    }
}
