package dev.pomobros.room.domain.timer;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The sequence of phases a {@link PhaseTimer} walks through (SPEC §3.2): durations, how often the long break comes and
 * the optional number of cycles.
 *
 * <p>It only checks that the plan is coherent. The product ranges (for example, focus between 5 and 90 minutes) belong
 * to the room settings, which build the plan.
 *
 * @param planning window to write the micro-goal; zero means no {@link Phase#PLANNING} phase
 * @param longBreakEvery the long break follows the focus of every cycle that is a multiple of this number
 * @param targetCycles cycles after which the timer finishes; empty means it never finishes on its own
 */
public record PhasePlan(
        Duration planning,
        Duration focus,
        Duration shortBreak,
        Duration longBreak,
        int longBreakEvery,
        OptionalInt targetCycles) {

    /** The phase that comes next, with its cycle and duration. */
    public record Step(Phase phase, int cycle, Duration duration) {}

    public PhasePlan {
        requireWholeMillis("planning", planning);
        requireWholeMillis("focus", focus);
        requireWholeMillis("shortBreak", shortBreak);
        requireWholeMillis("longBreak", longBreak);
        if (planning.isNegative()) {
            throw new IllegalArgumentException("planning must not be negative: " + planning);
        }
        requirePositive("focus", focus);
        requirePositive("shortBreak", shortBreak);
        requirePositive("longBreak", longBreak);
        if (longBreakEvery < 1) {
            throw new IllegalArgumentException("longBreakEvery must be at least 1: " + longBreakEvery);
        }
        Objects.requireNonNull(targetCycles, "targetCycles");
        if (targetCycles.isPresent() && targetCycles.getAsInt() < 1) {
            throw new IllegalArgumentException("targetCycles must be at least 1: " + targetCycles.getAsInt());
        }
    }

    public boolean hasPlanning() {
        return !planning.isZero();
    }

    /**
     * The phase a cycle starts with: {@link Phase#PLANNING} if there is a planning window, else {@link Phase#FOCUS}.
     */
    public Step firstStep(int cycle) {
        requireCycle(cycle);
        Phase phase = hasPlanning() ? Phase.PLANNING : Phase.FOCUS;
        return new Step(phase, cycle, durationOf(phase));
    }

    /**
     * What follows {@code phase} of {@code cycle}: empty when the timer has to finish (the break of the last target
     * cycle).
     */
    public Optional<Step> next(Phase phase, int cycle) {
        requireCycle(cycle);
        return switch (phase) {
            case PLANNING -> Optional.of(new Step(Phase.FOCUS, cycle, focus));
            case FOCUS -> {
                Phase breakPhase = cycle % longBreakEvery == 0 ? Phase.LONG_BREAK : Phase.SHORT_BREAK;
                yield Optional.of(new Step(breakPhase, cycle, durationOf(breakPhase)));
            }
            case SHORT_BREAK, LONG_BREAK -> isLastCycle(cycle) ? Optional.empty() : Optional.of(firstStep(cycle + 1));
        };
    }

    public Duration durationOf(Phase phase) {
        return switch (phase) {
            case PLANNING -> {
                if (!hasPlanning()) {
                    throw new IllegalArgumentException("this plan has no planning phase");
                }
                yield planning;
            }
            case FOCUS -> focus;
            case SHORT_BREAK -> shortBreak;
            case LONG_BREAK -> longBreak;
        };
    }

    public boolean isLastCycle(int cycle) {
        return targetCycles.isPresent() && cycle >= targetCycles.getAsInt();
    }

    private static void requireWholeMillis(String name, Duration duration) {
        Objects.requireNonNull(duration, name);
        if (duration.toNanosPart() % 1_000_000 != 0) {
            throw new IllegalArgumentException(name + " must be a whole number of milliseconds: " + duration);
        }
    }

    private static void requirePositive(String name, Duration duration) {
        if (duration.isZero() || duration.isNegative()) {
            throw new IllegalArgumentException(name + " must be positive: " + duration);
        }
    }

    private static void requireCycle(int cycle) {
        if (cycle < 1) {
            throw new IllegalArgumentException("cycles are numbered from 1: " + cycle);
        }
    }
}
