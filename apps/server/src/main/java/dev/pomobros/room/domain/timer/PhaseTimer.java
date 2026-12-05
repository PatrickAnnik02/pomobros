package dev.pomobros.room.domain.timer;

import dev.pomobros.room.domain.timer.TimerState.Finished;
import dev.pomobros.room.domain.timer.TimerState.Idle;
import dev.pomobros.room.domain.timer.TimerState.Paused;
import dev.pomobros.room.domain.timer.TimerState.Running;
import dev.pomobros.shared.error.DomainException;
import dev.pomobros.shared.error.ErrorCode;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Reusable state machine that walks through the phases of a {@link PhasePlan} (SPEC §3.3). It knows nothing about
 * rooms, participants or strict mode: those rules belong to the room mode, which calls this class.
 *
 * <p>Contract:
 *
 * <ul>
 *   <li><b>Catch-up first.</b> A command must not run while a deadline is due: the caller first applies
 *       {@link #advanceIfDue(Instant)}, then the command. Commands are atomic: a rejected command changes nothing.
 *   <li><b>No drift.</b> A phase that starts because the previous one ended starts at the previous {@code endsAt}, not
 *       at {@code now}.
 *   <li><b>{@code phaseSeq}</b> increases with every change of state (phase change, pause, resume, stop, reset), so a
 *       deadline scheduled for an earlier state is recognized as stale.
 *   <li>Instants are truncated to milliseconds, the precision of the protocol (ADR 0014). If the clock goes back, a
 *       running phase uses its {@code startedAt} as the earliest {@code now}, so no phase lasts longer than planned.
 * </ul>
 *
 * <p>Not thread-safe: the room serializes every call under its lock (ADR 0008).
 */
public final class PhaseTimer {

    /** Upper bound of phase changes in one catch-up. Later calls continue where it stopped (SPEC §5.2). */
    public static final int MAX_CATCH_UP_TRANSITIONS = 1_000;

    private PhasePlan plan;
    private TimerState state = TimerState.IDLE;
    private long phaseSeq;

    public PhaseTimer(PhasePlan plan) {
        this.plan = Objects.requireNonNull(plan, "plan");
    }

    public PhasePlan plan() {
        return plan;
    }

    public TimerState state() {
        return state;
    }

    public long phaseSeq() {
        return phaseSeq;
    }

    /** The current state, its {@code phaseSeq} and the planned duration of the current phase. */
    public TimerSnapshot snapshot() {
        Optional<Duration> phaseDuration = switch (state) {
            case Running running -> Optional.of(plan.durationOf(running.phase()));
            case Paused paused -> Optional.of(plan.durationOf(paused.phase()));
            case Idle _, Finished _ -> Optional.empty();
        };
        return new TimerSnapshot(state, phaseSeq, phaseDuration);
    }

    /** The end of the running phase, if a phase is running. */
    public Optional<TimerDeadline> nextDeadline() {
        return state instanceof Running running
                ? Optional.of(new TimerDeadline(phaseSeq, running.endsAt()))
                : Optional.empty();
    }

    /** Whether the running phase has already ended at {@code now}. */
    public boolean isDue(Instant now) {
        return state instanceof Running running && !millis(now).isBefore(running.endsAt());
    }

    /** {@code Idle → Running(first phase, 1)}. */
    public TimerTransition start(Instant now) {
        Instant at = millis(now);
        if (!(state instanceof Idle)) {
            throw invalid("start", state);
        }
        return moveTo(enter(plan.firstStep(1), at), TransitionCause.START, at);
    }

    /** {@code Running(p, n) → Paused(p, n, remaining)}. */
    public TimerTransition pause(Instant now) {
        requireNotDue(now);
        if (!(state instanceof Running running)) {
            throw invalid("pause", state);
        }
        Instant at = notBefore(millis(now), running.startedAt());
        Duration remaining = Duration.between(at, running.endsAt());
        return moveTo(new Paused(running.phase(), running.cycle(), remaining), TransitionCause.PAUSE, at);
    }

    /** {@code Paused(p, n, r) → Running(p, n)} with {@code startedAt = now} and {@code endsAt = now + r}. */
    public TimerTransition resume(Instant now) {
        Instant at = millis(now);
        if (!(state instanceof Paused paused)) {
            throw invalid("resume", state);
        }
        Running running = new Running(paused.phase(), paused.cycle(), at, at.plus(paused.remaining()));
        return moveTo(running, TransitionCause.RESUME, at);
    }

    /**
     * Ends the running phase now and enters the next one; after the break of the last target cycle the timer finishes.
     *
     * @param expectedPhaseSeq the {@code phaseSeq} the client saw; if it is not the current one, the phase it wanted to
     *     skip already ended and the command is rejected with {@link ErrorCode#STALE_PHASE}
     */
    public TimerTransition skip(Instant now, long expectedPhaseSeq) {
        requireNotDue(now);
        if (!(state instanceof Running running)) {
            throw invalid("skip", state);
        }
        if (expectedPhaseSeq != phaseSeq) {
            throw new DomainException(
                    ErrorCode.STALE_PHASE,
                    "skip expected phaseSeq " + expectedPhaseSeq + " but the current one is " + phaseSeq);
        }
        Instant at = notBefore(millis(now), running.startedAt());
        return moveTo(stateAfter(running, at), TransitionCause.SKIP, at);
    }

    /** {@code Running or Paused → Idle}. The next start begins at cycle 1. */
    public TimerTransition stop(Instant now) {
        requireNotDue(now);
        Instant at = millis(now);
        if (state instanceof Running running) {
            at = notBefore(at, running.startedAt());
        } else if (!(state instanceof Paused)) {
            throw invalid("stop", state);
        }
        return moveTo(TimerState.IDLE, TransitionCause.STOP, at);
    }

    /** {@code Finished → Idle}. */
    public TimerTransition reset(Instant now) {
        Instant at = millis(now);
        if (!(state instanceof Finished)) {
            throw invalid("reset", state);
        }
        return moveTo(TimerState.IDLE, TransitionCause.RESET, at);
    }

    /**
     * Applies every phase change whose deadline is at or before {@code now}, each one starting at the previous
     * {@code endsAt}. Returns them in order; empty if nothing was due. Stops after {@link #MAX_CATCH_UP_TRANSITIONS}.
     */
    public List<TimerTransition> advanceIfDue(Instant now) {
        Instant at = millis(now);
        List<TimerTransition> transitions = new ArrayList<>();
        while (transitions.size() < MAX_CATCH_UP_TRANSITIONS
                && state instanceof Running running
                && !at.isBefore(running.endsAt())) {
            transitions.add(moveTo(stateAfter(running, running.endsAt()), TransitionCause.DEADLINE, running.endsAt()));
        }
        return List.copyOf(transitions);
    }

    /**
     * Replaces the plan. Only allowed while idle (SPEC §1.3: durations change with the timer stopped). Not a change of
     * timer state, so {@code phaseSeq} stays the same.
     */
    public void changePlan(PhasePlan newPlan) {
        Objects.requireNonNull(newPlan, "newPlan");
        if (!(state instanceof Idle)) {
            throw new DomainException(
                    ErrorCode.TIMER_MUST_BE_IDLE, "the plan can only change while the timer is idle; it is " + state);
        }
        this.plan = newPlan;
    }

    private TimerState stateAfter(Running running, Instant at) {
        return plan.next(running.phase(), running.cycle())
                .<TimerState>map(step -> enter(step, at))
                .orElse(TimerState.FINISHED);
    }

    private static Running enter(PhasePlan.Step step, Instant at) {
        return new Running(step.phase(), step.cycle(), at, at.plus(step.duration()));
    }

    private TimerTransition moveTo(TimerState next, TransitionCause cause, Instant at) {
        TimerState previous = state;
        state = next;
        phaseSeq++;
        return new TimerTransition(previous, next, cause, at, phaseSeq);
    }

    private void requireNotDue(Instant now) {
        if (isDue(now)) {
            throw new IllegalStateException(
                    "a deadline is due at " + now + "; apply advanceIfDue(now) before the command");
        }
    }

    private static DomainException invalid(String command, TimerState state) {
        return new DomainException(ErrorCode.INVALID_TRANSITION, command + " is not allowed in state " + state);
    }

    private static Instant millis(Instant instant) {
        return Objects.requireNonNull(instant, "now").truncatedTo(ChronoUnit.MILLIS);
    }

    private static Instant notBefore(Instant instant, Instant earliest) {
        return instant.isBefore(earliest) ? earliest : instant;
    }
}
