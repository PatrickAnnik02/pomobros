package dev.pomobros.room.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.pomobros.room.domain.timer.PhasePlan;
import dev.pomobros.shared.error.DomainException;
import dev.pomobros.shared.error.ErrorCode;
import java.time.Duration;
import java.util.Optional;
import java.util.OptionalInt;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RoomSettingsTest {

    private static RoomSettings settings(Duration planning, Duration focus, Duration shortBreak, Duration longBreak) {
        return new RoomSettings(
                planning, focus, shortBreak, longBreak, 4, OptionalInt.empty(), false, Optional.empty());
    }

    private static RoomSettings withFocus(Duration focus) {
        return settings(Duration.ofSeconds(60), focus, Duration.ofMinutes(5), Duration.ofMinutes(15));
    }

    private static void assertInvalid(ThrowingCallable callable, String field) {
        assertThatThrownBy(callable).isInstanceOfSatisfying(DomainException.class, e -> {
            assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED);
            assertThat(e.field()).contains(field);
        });
    }

    @Test
    void defaultsMatchTheSpec() {
        RoomSettings defaults = RoomSettings.defaults();

        assertThat(defaults.planning()).isEqualTo(Duration.ofSeconds(60));
        assertThat(defaults.focus()).isEqualTo(Duration.ofMinutes(25));
        assertThat(defaults.shortBreak()).isEqualTo(Duration.ofMinutes(5));
        assertThat(defaults.longBreak()).isEqualTo(Duration.ofMinutes(15));
        assertThat(defaults.longBreakEvery()).isEqualTo(4);
        assertThat(defaults.targetCycles()).isEmpty();
        assertThat(defaults.strict()).isFalse();
        assertThat(defaults.externalLink()).isEmpty();
        assertThat(DurationLimits.STANDARD.check(defaults)).isSameAs(defaults);
    }

    @ParameterizedTest
    @ValueSource(longs = {0, 30_000, 60_000, 90_000})
    void planningAcceptsOnlyItsFourOptions(long millis) {
        RoomSettings settings = settings(
                Duration.ofMillis(millis), Duration.ofMinutes(25), Duration.ofMinutes(5), Duration.ofMinutes(15));

        assertThat(settings.goalsEnabled()).isEqualTo(millis > 0);
    }

    @ParameterizedTest
    @ValueSource(longs = {1, 15_000, 45_000, 120_000})
    void planningRejectsAnyOtherValue(long millis) {
        assertInvalid(
                () -> settings(
                        Duration.ofMillis(millis),
                        Duration.ofMinutes(25),
                        Duration.ofMinutes(5),
                        Duration.ofMinutes(15)),
                "planningMs");
    }

    @Test
    void standardLimits_acceptTheProductRanges() {
        DurationLimits.STANDARD.check(
                settings(Duration.ZERO, Duration.ofMinutes(5), Duration.ofMinutes(1), Duration.ofMinutes(5)));
        DurationLimits.STANDARD.check(
                settings(Duration.ZERO, Duration.ofMinutes(90), Duration.ofMinutes(30), Duration.ofMinutes(60)));
    }

    @Test
    void standardLimits_rejectDurationsBelowTheProductMinimums() {
        assertInvalid(
                () -> DurationLimits.STANDARD.check(
                        withFocus(Duration.ofMinutes(5).minusMillis(1))),
                "focusMs");
        assertInvalid(
                () -> DurationLimits.STANDARD.check(settings(
                        Duration.ZERO, Duration.ofMinutes(25), Duration.ofSeconds(59), Duration.ofMinutes(15))),
                "shortBreakMs");
        assertInvalid(
                () -> DurationLimits.STANDARD.check(
                        settings(Duration.ZERO, Duration.ofMinutes(25), Duration.ofMinutes(5), Duration.ofMinutes(4))),
                "longBreakMs");
    }

    @Test
    void shortDurationLimits_acceptSecondsForFocusAndBreaks_butKeepPlanningOptions() {
        RoomSettings fast =
                settings(Duration.ofSeconds(30), Duration.ofSeconds(3), Duration.ofSeconds(1), Duration.ofSeconds(2));

        assertThat(DurationLimits.SHORT_DURATIONS_ALLOWED.check(fast)).isSameAs(fast);
        assertInvalid(() -> DurationLimits.STANDARD.check(fast), "focusMs");
        assertInvalid(
                () -> settings(
                        Duration.ofSeconds(5), Duration.ofSeconds(3), Duration.ofSeconds(1), Duration.ofSeconds(2)),
                "planningMs");
    }

    @Test
    void maximumsApplyInEveryProfile() {
        assertInvalid(() -> withFocus(Duration.ofMinutes(90).plusMillis(1)), "focusMs");
        assertInvalid(
                () -> settings(Duration.ZERO, Duration.ofMinutes(25), Duration.ofMinutes(31), Duration.ofMinutes(15)),
                "shortBreakMs");
        assertInvalid(
                () -> settings(Duration.ZERO, Duration.ofMinutes(25), Duration.ofMinutes(5), Duration.ofMinutes(61)),
                "longBreakMs");
        assertInvalid(() -> withFocus(Duration.ofMillis(999)), "focusMs");
        assertInvalid(() -> withFocus(Duration.ofMinutes(25).plusNanos(1)), "focusMs");
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 9})
    void longBreakEveryMustBeBetweenTwoAndEight(int every) {
        assertInvalid(
                () -> new RoomSettings(
                        Duration.ZERO,
                        Duration.ofMinutes(25),
                        Duration.ofMinutes(5),
                        Duration.ofMinutes(15),
                        every,
                        OptionalInt.empty(),
                        false,
                        Optional.empty()),
                "longBreakEvery");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 25})
    void targetCyclesMustBeBetweenOneAndTwentyFour(int target) {
        assertInvalid(
                () -> new RoomSettings(
                        Duration.ZERO,
                        Duration.ofMinutes(25),
                        Duration.ofMinutes(5),
                        Duration.ofMinutes(15),
                        4,
                        OptionalInt.of(target),
                        false,
                        Optional.empty()),
                "targetCycles");
    }

    @Test
    void phasePlanCarriesTheTimingSettings() {
        RoomSettings settings = new RoomSettings(
                Duration.ofSeconds(90),
                Duration.ofMinutes(50),
                Duration.ofMinutes(10),
                Duration.ofMinutes(30),
                3,
                OptionalInt.of(6),
                true,
                Optional.empty());

        assertThat(settings.toPhasePlan())
                .isEqualTo(new PhasePlan(
                        Duration.ofSeconds(90),
                        Duration.ofMinutes(50),
                        Duration.ofMinutes(10),
                        Duration.ofMinutes(30),
                        3,
                        OptionalInt.of(6)));
    }

    @Test
    void externalLinkCanBeReplacedOrCleared() {
        ExternalLink link = ExternalLink.parse("https://discord.gg/abc");

        RoomSettings withLink = RoomSettings.defaults().withExternalLink(Optional.of(link));

        assertThat(withLink.externalLink()).contains(link);
        assertThat(withLink.withExternalLink(Optional.empty())).isEqualTo(RoomSettings.defaults());
    }
}
