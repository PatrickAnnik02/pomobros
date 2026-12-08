package dev.pomobros.shared.error;

/**
 * Stable error codes of the contract (SPEC §4). The UI translates them ({@code errors.<CODE>}); they are never renamed.
 * Codes are added as the rules that produce them are implemented.
 */
public enum ErrorCode {
    /** The command is reserved to the host (SPEC §3.3, §4.5). */
    NOT_HOST,
    /** The command is not valid in the current state (SPEC §3.3). */
    INVALID_TRANSITION,
    /** Pause and skip are not allowed during focus in a strict room (SPEC §3.3). */
    NOT_ALLOWED_IN_STRICT_FOCUS,
    /** The command refers to a phase that already ended ({@code expectedPhaseSeq} is not the current one). */
    STALE_PHASE,
    /** The change needs the timer to be idle (stopped). */
    TIMER_MUST_BE_IDLE,
    /** A value does not meet its rules (SPEC §3.2). */
    VALIDATION_FAILED,
    /** The external link is not an absolute {@code https} URL without credentials (SPEC §3.2). */
    INVALID_EXTERNAL_LINK,
    /** Another participant of the room already has, or had, that nickname (SPEC §3.2). */
    NICKNAME_TAKEN,
    /** The room already has as many participants as its capacity allows (SPEC §3.2). */
    ROOM_FULL,
    /** No live room has that code or id: it never existed, it expired or the server restarted. */
    ROOM_NOT_FOUND,
    /** The reconnect token does not belong to any participant of the room. */
    INVALID_TOKEN,
    /** The client speaks a protocol version the server does not support (SPEC §4.1). */
    UNSUPPORTED_PROTOCOL_VERSION,
    /** A STOMP SEND or SUBSCRIBE to a destination outside the participant's room (SPEC §4.3). */
    FORBIDDEN_DESTINATION,
    /**
     * An HTTP request the API cannot take as it is, outside the domain's rules: an unsupported method or media type, a
     * route that does not exist (SPEC §4.2).
     */
    BAD_REQUEST,
    /** An unexpected failure of the server (SPEC §4.2). Its details go to the log, never to the client. */
    INTERNAL_ERROR
}
