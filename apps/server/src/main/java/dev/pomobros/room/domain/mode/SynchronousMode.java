package dev.pomobros.room.domain.mode;

import dev.pomobros.room.domain.RoomSettings;
import dev.pomobros.room.domain.event.DomainEvent;
import dev.pomobros.room.domain.event.PhaseChanged;
import dev.pomobros.room.domain.event.TimerFinished;
import dev.pomobros.room.domain.event.TimerPaused;
import dev.pomobros.room.domain.event.TimerReset;
import dev.pomobros.room.domain.event.TimerResumed;
import dev.pomobros.room.domain.event.TimerStopped;
import dev.pomobros.room.domain.timer.Phase;
import dev.pomobros.room.domain.timer.PhaseTimer;
import dev.pomobros.room.domain.timer.TimerDeadline;
import dev.pomobros.room.domain.timer.TimerSnapshot;
import dev.pomobros.room.domain.timer.TimerState;
import dev.pomobros.room.domain.timer.TimerTransition;
import dev.pomobros.room.domain.timer.TransitionCause;
import dev.pomobros.shared.error.DomainException;
import dev.pomobros.shared.error.ErrorCode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The MVP mode (SPEC §3.4): one {@link PhaseTimer} shared by the whole room and controlled by the host.
 *
 * <p>It adds the strict-mode rules on top of the timer, which does not know them: during focus in a strict room,
 * {@code pause} and {@code skip} are rejected with {@link ErrorCode#NOT_ALLOWED_IN_STRICT_FOCUS}. A {@code skip} whose
 * {@code expectedPhaseSeq} is stale is rejected with {@link ErrorCode#STALE_PHASE} first: the host meant to skip a
 * phase that already ended, not the current focus.
 *
 * <p>Phase 2 adds the committed participants, blocks, streak and Domino (stop during a strict focus).
 */
public final class SynchronousMode implements RoomMode {

    private final PhaseTimer timer;

    public SynchronousMode(RoomSettings settings) {
        this.timer = new PhaseTimer(settings.toPhasePlan());
    }

    public TimerSnapshot timer() {
        return timer.snapshot();
    }

    @Override
    public List<DomainEvent> handle(ModeCommand command, ModeContext context) {
        return switch (command) {
            case TimerCommand timerCommand -> List.of(eventFor(apply(timerCommand, context)));
        };
    }

    @Override
    public List<DomainEvent> advanceIfDue(Instant now) {
        List<TimerTransition> transitions = new ArrayList<>();
        // PhaseTimer bounds each call; the room must leave this method with nothing due.
        for (List<TimerTransition> batch = timer.advanceIfDue(now); !batch.isEmpty(); batch = timer.advanceIfDue(now)) {
            transitions.addAll(batch);
        }
        if (transitions.isEmpty()) {
            return List.of();
        }
        // One event with the final state, however many phases the catch-up crossed (SPEC §5.2).
        return List.of(eventFor(transitions.getLast()));
    }

    @Override
    public ModeSnapshot snapshot() {
        return new SynchronousModeSnapshot(timer.snapshot());
    }

    @Override
    public boolean isDue(Instant now) {
        return timer.isDue(now);
    }

    @Override
    public Optional<Instant> nextDeadline() {
        return timer.nextDeadline().map(TimerDeadline::at);
    }

    private TimerTransition apply(TimerCommand command, ModeContext context) {
        Instant now = context.now();
        return switch (command) {
            case TimerCommand.Start _ -> timer.start(now);
            case TimerCommand.Pause _ -> {
                rejectDuringStrictFocus(context, "pause");
                yield timer.pause(now);
            }
            case TimerCommand.Resume _ -> timer.resume(now);
            case TimerCommand.Skip(long expectedPhaseSeq) -> {
                if (expectedPhaseSeq == timer.phaseSeq()) {
                    rejectDuringStrictFocus(context, "skip");
                }
                yield timer.skip(now, expectedPhaseSeq);
            }
            case TimerCommand.Stop _ -> timer.stop(now);
            case TimerCommand.Reset _ -> timer.reset(now);
        };
    }

    private void rejectDuringStrictFocus(ModeContext context, String command) {
        if (context.settings().strict()
                && timer.state() instanceof TimerState.Running running
                && running.phase() == Phase.FOCUS) {
            throw new DomainException(
                    ErrorCode.NOT_ALLOWED_IN_STRICT_FOCUS, command + " is not allowed during focus in a strict room");
        }
    }

    /** The event for the timer as it is after {@code transition}, which must be the last one applied. */
    private DomainEvent eventFor(TimerTransition transition) {
        TimerSnapshot snapshot = timer.snapshot();
        TransitionCause cause = transition.cause();
        return switch (cause) {
            case START, DEADLINE, SKIP ->
                snapshot.state() instanceof TimerState.Finished
                        ? new TimerFinished(snapshot)
                        : new PhaseChanged(cause, snapshot);
            case PAUSE -> new TimerPaused(snapshot);
            case RESUME -> new TimerResumed(snapshot);
            case STOP -> new TimerStopped(snapshot);
            case RESET -> new TimerReset(snapshot);
        };
    }
}
