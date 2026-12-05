package dev.pomobros.room.domain.timer;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Execution state of a {@link PhaseTimer} (SPEC §3.3). {@link Running} and {@link Paused} carry the phase and its
 * cycle; {@link Idle} and {@link Finished} do not.
 */
public sealed interface TimerState {

    Idle IDLE = new Idle();
    Finished FINISHED = new Finished();

    /** Not started, or stopped. The next start begins at cycle 1. */
    record Idle() implements TimerState {}

    /** A phase in progress. The phase ends at {@code endsAt}; it is in epoch-millisecond precision. */
    record Running(Phase phase, int cycle, Instant startedAt, Instant endsAt) implements TimerState {
        public Running {
            Objects.requireNonNull(phase, "phase");
            Objects.requireNonNull(startedAt, "startedAt");
            Objects.requireNonNull(endsAt, "endsAt");
            requireCycle(cycle);
            if (!endsAt.isAfter(startedAt)) {
                throw new IllegalArgumentException("endsAt must be after startedAt: " + startedAt + " / " + endsAt);
            }
        }
    }

    /** A phase on hold, keeping what was left of it. */
    record Paused(Phase phase, int cycle, Duration remaining) implements TimerState {
        public Paused {
            Objects.requireNonNull(phase, "phase");
            Objects.requireNonNull(remaining, "remaining");
            requireCycle(cycle);
            if (remaining.isZero() || remaining.isNegative()) {
                throw new IllegalArgumentException("remaining must be positive: " + remaining);
            }
        }
    }

    /** The break of the last target cycle ended. Only {@code reset} leaves this state. */
    record Finished() implements TimerState {}

    private static void requireCycle(int cycle) {
        if (cycle < 1) {
            throw new IllegalArgumentException("cycles are numbered from 1: " + cycle);
        }
    }
}
