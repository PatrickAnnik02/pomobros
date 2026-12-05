package dev.pomobros.room.domain.timer;

import dev.pomobros.room.domain.timer.TimerState.Finished;
import dev.pomobros.room.domain.timer.TimerState.Idle;
import dev.pomobros.room.domain.timer.TimerState.Paused;
import dev.pomobros.room.domain.timer.TimerState.Running;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable picture of a {@link PhaseTimer}: what events and snapshots carry (SPEC §4.6, {@code timer}).
 *
 * @param phaseDuration the planned duration of the current phase; present only while a phase is running or paused. It
 *     is not {@code endsAt − startedAt}: after a resume, that is only what was left of the phase.
 */
public record TimerSnapshot(TimerState state, long phaseSeq, Optional<Duration> phaseDuration) {

    public TimerSnapshot {
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(phaseDuration, "phaseDuration");
        if (phaseSeq < 0) {
            throw new IllegalArgumentException("phaseSeq must not be negative: " + phaseSeq);
        }
        switch (state) {
            case Running running -> {
                Duration planned = requireDuration(state, phaseDuration);
                if (Duration.between(running.startedAt(), running.endsAt()).compareTo(planned) > 0) {
                    throw new IllegalArgumentException("a running phase cannot last longer than planned: " + state);
                }
            }
            case Paused paused -> {
                if (paused.remaining().compareTo(requireDuration(state, phaseDuration)) > 0) {
                    throw new IllegalArgumentException("a paused phase cannot have more left than planned: " + state);
                }
            }
            case Idle _, Finished _ -> {
                if (phaseDuration.isPresent()) {
                    throw new IllegalArgumentException("only a running or paused phase has a duration: " + state);
                }
            }
        }
    }

    private static Duration requireDuration(TimerState state, Optional<Duration> phaseDuration) {
        return phaseDuration.orElseThrow(
                () -> new IllegalArgumentException("a running or paused phase needs its duration: " + state));
    }
}
