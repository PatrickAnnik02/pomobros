package dev.pomobros.room.domain.timer;

/**
 * Why the timer changed state. {@link #START}, {@link #DEADLINE} and {@link #SKIP} match the {@code cause} of
 * {@code PHASE_CHANGED} (SPEC §4.6); the rest map to the {@code TIMER_*} events.
 */
public enum TransitionCause {
    START,
    DEADLINE,
    SKIP,
    PAUSE,
    RESUME,
    STOP,
    RESET
}
