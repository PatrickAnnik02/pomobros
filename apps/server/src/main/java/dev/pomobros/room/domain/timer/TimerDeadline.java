package dev.pomobros.room.domain.timer;

import java.time.Instant;
import java.util.Objects;

/**
 * When the current phase ends. The scheduler keeps {@code phaseSeq} with the job so that a job left over from an
 * earlier state is recognized as stale (SPEC §5.2).
 */
public record TimerDeadline(long phaseSeq, Instant at) {

    public TimerDeadline {
        Objects.requireNonNull(at, "at");
    }
}
