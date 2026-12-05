package dev.pomobros.room.domain.mode;

/**
 * A command the room delegates to its mode (SPEC §3.6). The room checks the role before delegating; the mode applies
 * its own rules.
 */
public sealed interface ModeCommand permits TimerCommand {

    /** Whether only the host may send it. */
    boolean requiresHost();
}
