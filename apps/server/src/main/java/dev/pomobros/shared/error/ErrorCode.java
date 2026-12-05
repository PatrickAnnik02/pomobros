package dev.pomobros.shared.error;

/**
 * Stable error codes of the contract (SPEC §4). The UI translates them ({@code errors.<CODE>}); they are never renamed.
 * Codes are added as the rules that produce them are implemented.
 */
public enum ErrorCode {
    /** The command is not valid in the current state (SPEC §3.3). */
    INVALID_TRANSITION,
    /** The command refers to a phase that already ended ({@code expectedPhaseSeq} is not the current one). */
    STALE_PHASE,
    /** The change needs the timer to be idle (stopped). */
    TIMER_MUST_BE_IDLE,
    /** A value does not meet its rules (SPEC §3.2). */
    VALIDATION_FAILED,
    /** The external link is not an absolute {@code https} URL without credentials (SPEC §3.2). */
    INVALID_EXTERNAL_LINK
}
