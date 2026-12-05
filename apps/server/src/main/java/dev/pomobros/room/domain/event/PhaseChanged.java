package dev.pomobros.room.domain.event;

import dev.pomobros.room.domain.timer.TimerSnapshot;
import dev.pomobros.room.domain.timer.TimerState;
import dev.pomobros.room.domain.timer.TransitionCause;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * A phase started ({@code PHASE_CHANGED}): by {@code start}, by {@code skip} or because the previous phase ended. A
 * catch-up over several phases is reported as one event with the final phase (SPEC §5.2). When the timer finishes
 * instead, the event is {@link TimerFinished}.
 *
 * @param cause {@link TransitionCause#START}, {@link TransitionCause#DEADLINE} or {@link TransitionCause#SKIP}
 */
public record PhaseChanged(TransitionCause cause, TimerSnapshot timer) implements TimerEvent {

    private static final Set<TransitionCause> CAUSES =
            EnumSet.of(TransitionCause.START, TransitionCause.DEADLINE, TransitionCause.SKIP);

    public PhaseChanged {
        Objects.requireNonNull(cause, "cause");
        if (!CAUSES.contains(cause)) {
            throw new IllegalArgumentException("a phase changes by START, DEADLINE or SKIP, not " + cause);
        }
        TimerStates.require(timer, TimerState.Running.class, "PhaseChanged");
    }
}
