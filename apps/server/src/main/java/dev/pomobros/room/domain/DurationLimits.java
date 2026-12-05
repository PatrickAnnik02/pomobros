package dev.pomobros.room.domain;

import dev.pomobros.shared.error.DomainException;
import dev.pomobros.shared.error.ErrorCode;
import java.time.Duration;

/**
 * Minimum durations of focus and breaks (SPEC §3.2). {@link #STANDARD} is the product rule; the {@code dev},
 * {@code test} and {@code e2e} profiles use {@link #SHORT_DURATIONS_ALLOWED} (flag
 * {@code pomobros.timer.allow-short-durations}) so that a whole cycle takes seconds. The maximums are the same in both.
 */
public enum DurationLimits {
    STANDARD(Duration.ofMinutes(5), Duration.ofMinutes(1), Duration.ofMinutes(5)),
    SHORT_DURATIONS_ALLOWED(Duration.ofSeconds(1), Duration.ofSeconds(1), Duration.ofSeconds(1));

    static final Duration MAX_FOCUS = Duration.ofMinutes(90);
    static final Duration MAX_SHORT_BREAK = Duration.ofMinutes(30);
    static final Duration MAX_LONG_BREAK = Duration.ofMinutes(60);

    private final Duration minFocus;
    private final Duration minShortBreak;
    private final Duration minLongBreak;

    DurationLimits(Duration minFocus, Duration minShortBreak, Duration minLongBreak) {
        this.minFocus = minFocus;
        this.minShortBreak = minShortBreak;
        this.minLongBreak = minLongBreak;
    }

    /** Rejects settings whose durations are below these minimums. Returns them unchanged otherwise. */
    public RoomSettings check(RoomSettings settings) {
        requireAtLeast("focusMs", settings.focus(), minFocus);
        requireAtLeast("shortBreakMs", settings.shortBreak(), minShortBreak);
        requireAtLeast("longBreakMs", settings.longBreak(), minLongBreak);
        return settings;
    }

    private static void requireAtLeast(String field, Duration value, Duration min) {
        if (value.compareTo(min) < 0) {
            throw new DomainException(
                    ErrorCode.VALIDATION_FAILED, field, field + " must be at least " + min.toMillis() + " ms");
        }
    }
}
