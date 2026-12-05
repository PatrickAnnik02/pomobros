package dev.pomobros.room.domain.timer;

import java.time.Instant;
import java.util.Objects;

/**
 * One change of state of a {@link PhaseTimer}. The room mode turns transitions into domain events and applies its own
 * rules to them (blocks, streak, Domino).
 *
 * @param at when the change happened: the deadline itself for {@link TransitionCause#DEADLINE}, the command time
 *     otherwise
 * @param phaseSeq the timer's {@code phaseSeq} after the change
 */
public record TimerTransition(TimerState from, TimerState to, TransitionCause cause, Instant at, long phaseSeq) {

    public TimerTransition {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(cause, "cause");
        Objects.requireNonNull(at, "at");
    }
}
