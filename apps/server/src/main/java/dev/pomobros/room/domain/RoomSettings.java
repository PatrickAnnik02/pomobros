package dev.pomobros.room.domain;

import dev.pomobros.room.domain.timer.PhasePlan;
import dev.pomobros.shared.error.DomainException;
import dev.pomobros.shared.error.ErrorCode;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Per-room configuration (SPEC §3.2). The constructor checks every rule that does not depend on the profile; the
 * minimum durations of focus and breaks are checked by {@link DurationLimits}, which the application applies with the
 * limits of its profile.
 *
 * @param planning window to write the micro-goal: 0, 30, 60 or 90 s; zero means no micro-goal and no planning phase
 * @param targetCycles cycles after which the session finishes (1 to 24); empty means no target
 */
public record RoomSettings(
        Duration planning,
        Duration focus,
        Duration shortBreak,
        Duration longBreak,
        int longBreakEvery,
        OptionalInt targetCycles,
        boolean strict,
        Optional<ExternalLink> externalLink) {

    public static final Set<Duration> PLANNING_OPTIONS =
            Set.of(Duration.ZERO, Duration.ofSeconds(30), Duration.ofSeconds(60), Duration.ofSeconds(90));
    public static final int MIN_LONG_BREAK_EVERY = 2;
    public static final int MAX_LONG_BREAK_EVERY = 8;
    public static final int MAX_TARGET_CYCLES = 24;

    private static final Duration MIN_ANY_DURATION = Duration.ofSeconds(1);

    public RoomSettings {
        Objects.requireNonNull(planning, "planning");
        Objects.requireNonNull(targetCycles, "targetCycles");
        Objects.requireNonNull(externalLink, "externalLink");
        if (!PLANNING_OPTIONS.contains(planning)) {
            throw invalid("planningMs", "planningMs must be 0, 30000, 60000 or 90000");
        }
        requireDuration("focusMs", focus, DurationLimits.MAX_FOCUS);
        requireDuration("shortBreakMs", shortBreak, DurationLimits.MAX_SHORT_BREAK);
        requireDuration("longBreakMs", longBreak, DurationLimits.MAX_LONG_BREAK);
        if (longBreakEvery < MIN_LONG_BREAK_EVERY || longBreakEvery > MAX_LONG_BREAK_EVERY) {
            throw invalid(
                    "longBreakEvery",
                    "longBreakEvery must be between " + MIN_LONG_BREAK_EVERY + " and " + MAX_LONG_BREAK_EVERY);
        }
        if (targetCycles.isPresent() && (targetCycles.getAsInt() < 1 || targetCycles.getAsInt() > MAX_TARGET_CYCLES)) {
            throw invalid("targetCycles", "targetCycles must be between 1 and " + MAX_TARGET_CYCLES);
        }
    }

    /** 60 s / 25 min / 5 min / 15 min / every 4 / no target / not strict / no link. */
    public static RoomSettings defaults() {
        return new RoomSettings(
                Duration.ofSeconds(60),
                Duration.ofMinutes(25),
                Duration.ofMinutes(5),
                Duration.ofMinutes(15),
                4,
                OptionalInt.empty(),
                false,
                Optional.empty());
    }

    public boolean goalsEnabled() {
        return !planning.isZero();
    }

    public PhasePlan toPhasePlan() {
        return new PhasePlan(planning, focus, shortBreak, longBreak, longBreakEvery, targetCycles);
    }

    /** The external link can change at any time; everything else only with the timer idle (checked by the room). */
    public RoomSettings withExternalLink(Optional<ExternalLink> link) {
        return new RoomSettings(planning, focus, shortBreak, longBreak, longBreakEvery, targetCycles, strict, link);
    }

    private static void requireDuration(String field, Duration value, Duration max) {
        Objects.requireNonNull(value, field);
        if (value.toNanosPart() % 1_000_000 != 0) {
            throw invalid(field, field + " must be a whole number of milliseconds");
        }
        if (value.compareTo(MIN_ANY_DURATION) < 0 || value.compareTo(max) > 0) {
            throw invalid(field, field + " must be between " + MIN_ANY_DURATION.toMillis() + " and " + max.toMillis());
        }
    }

    private static DomainException invalid(String field, String message) {
        return new DomainException(ErrorCode.VALIDATION_FAILED, field, message);
    }
}
