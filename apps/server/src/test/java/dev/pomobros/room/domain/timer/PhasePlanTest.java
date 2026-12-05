package dev.pomobros.room.domain.timer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.pomobros.room.domain.timer.PhasePlan.Step;
import java.time.Duration;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PhasePlanTest {

    private static final Duration PLANNING = Duration.ofSeconds(60);
    private static final Duration FOCUS = Duration.ofMinutes(25);
    private static final Duration SHORT_BREAK = Duration.ofMinutes(5);
    private static final Duration LONG_BREAK = Duration.ofMinutes(15);

    private static PhasePlan plan(Duration planning, OptionalInt targetCycles) {
        return new PhasePlan(planning, FOCUS, SHORT_BREAK, LONG_BREAK, 4, targetCycles);
    }

    @Test
    void cycleStartsWithPlanning_whenThePlanHasAPlanningWindow() {
        assertThat(plan(PLANNING, OptionalInt.empty()).firstStep(3)).isEqualTo(new Step(Phase.PLANNING, 3, PLANNING));
    }

    @Test
    void cycleStartsWithFocus_whenPlanningIsZero() {
        PhasePlan plan = plan(Duration.ZERO, OptionalInt.empty());

        assertThat(plan.hasPlanning()).isFalse();
        assertThat(plan.firstStep(1)).isEqualTo(new Step(Phase.FOCUS, 1, FOCUS));
    }

    @Test
    void planningIsFollowedByFocusOfTheSameCycle() {
        assertThat(plan(PLANNING, OptionalInt.empty()).next(Phase.PLANNING, 2))
                .contains(new Step(Phase.FOCUS, 2, FOCUS));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 5, 7})
    void focusIsFollowedByShortBreak_whenCycleIsNotAMultipleOfLongBreakEvery(int cycle) {
        assertThat(plan(PLANNING, OptionalInt.empty()).next(Phase.FOCUS, cycle))
                .contains(new Step(Phase.SHORT_BREAK, cycle, SHORT_BREAK));
    }

    @ParameterizedTest
    @ValueSource(ints = {4, 8, 12})
    void focusIsFollowedByLongBreak_whenCycleIsAMultipleOfLongBreakEvery(int cycle) {
        assertThat(plan(PLANNING, OptionalInt.empty()).next(Phase.FOCUS, cycle))
                .contains(new Step(Phase.LONG_BREAK, cycle, LONG_BREAK));
    }

    @Test
    void breakIsFollowedByTheNextCycle_skippingPlanningWhenThereIsNone() {
        assertThat(plan(PLANNING, OptionalInt.empty()).next(Phase.SHORT_BREAK, 1))
                .contains(new Step(Phase.PLANNING, 2, PLANNING));
        assertThat(plan(Duration.ZERO, OptionalInt.empty()).next(Phase.LONG_BREAK, 4))
                .contains(new Step(Phase.FOCUS, 5, FOCUS));
    }

    @Test
    void breakOfTheLastTargetCycleIsFollowedByNothing() {
        PhasePlan plan = plan(PLANNING, OptionalInt.of(2));

        assertThat(plan.next(Phase.SHORT_BREAK, 1)).isPresent();
        assertThat(plan.next(Phase.SHORT_BREAK, 2)).isEmpty();
        assertThat(plan.isLastCycle(2)).isTrue();
    }

    @Test
    void lastTargetCycleStillHasItsFocusAndBreak() {
        PhasePlan plan = plan(PLANNING, OptionalInt.of(1));

        assertThat(plan.next(Phase.PLANNING, 1)).contains(new Step(Phase.FOCUS, 1, FOCUS));
        assertThat(plan.next(Phase.FOCUS, 1)).contains(new Step(Phase.SHORT_BREAK, 1, SHORT_BREAK));
    }

    @Test
    void planWithoutPlanningHasNoPlanningDuration() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> plan(Duration.ZERO, OptionalInt.empty()).durationOf(Phase.PLANNING));
    }

    @Test
    void rejectsIncoherentPlans() {
        assertThatIllegalArgumentException().isThrownBy(() -> plan(Duration.ofSeconds(-1), OptionalInt.empty()));
        assertThatIllegalArgumentException()
                .isThrownBy(
                        () -> new PhasePlan(PLANNING, Duration.ZERO, SHORT_BREAK, LONG_BREAK, 4, OptionalInt.empty()));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new PhasePlan(PLANNING, FOCUS, SHORT_BREAK, LONG_BREAK, 0, OptionalInt.empty()));
        assertThatIllegalArgumentException().isThrownBy(() -> plan(PLANNING, OptionalInt.of(0)));
    }

    @Test
    void rejectsDurationsBelowMillisecondPrecision() {
        assertThatIllegalArgumentException()
                .isThrownBy(() ->
                        new PhasePlan(PLANNING, FOCUS.plusNanos(1), SHORT_BREAK, LONG_BREAK, 4, OptionalInt.empty()));
    }

    @Test
    void cyclesAreNumberedFromOne() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> plan(PLANNING, OptionalInt.empty()).next(Phase.FOCUS, 0));
    }
}
