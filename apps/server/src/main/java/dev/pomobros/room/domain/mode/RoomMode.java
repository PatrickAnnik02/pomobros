package dev.pomobros.room.domain.mode;

import dev.pomobros.room.domain.event.DomainEvent;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * How a room structures time (SPEC §3.6, ADR 0006). The room keeps what every mode shares (participants, host,
 * versioning) and delegates time to its mode.
 *
 * <p>The implementations live in this package: a sealed interface outside a named module only permits classes of its
 * own package.
 *
 * <p>Contract, as for {@code PhaseTimer}: the room calls {@link #advanceIfDue(Instant)} before any command at the same
 * instant, and a rejected command changes nothing.
 */
public sealed interface RoomMode permits SynchronousMode {

    /**
     * Applies a command. Returns its events, without versions (the room stamps them).
     *
     * @throws dev.pomobros.shared.error.DomainException if a rule rejects it; nothing changed then
     */
    List<DomainEvent> handle(ModeCommand command, ModeContext context);

    /** Applies everything that is due at {@code now}. Returns its events; empty if nothing was due. */
    List<DomainEvent> advanceIfDue(Instant now);

    /** Whether something is due at {@code now}, so that {@link #advanceIfDue(Instant)} would change the mode. */
    boolean isDue(Instant now);

    /** The earliest instant at which something becomes due, if any. The scheduler wakes the room up then. */
    Optional<Instant> nextDeadline();

    /** Immutable picture of the mode, for snapshots and previews. */
    ModeSnapshot snapshot();
}
