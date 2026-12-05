package dev.pomobros.room.infrastructure.ws;

import dev.pomobros.shared.error.ErrorCode;

/**
 * A frame the server refuses before it reaches the application: an unauthenticated {@code CONNECT} or a destination of
 * another room. {@link StompAuthInterceptor} answers it with an {@code ERROR} frame that carries the code, and the
 * session is closed (SPEC §4.3).
 */
public final class StompRejection extends RuntimeException {

    private final ErrorCode code;

    public StompRejection(ErrorCode code, String message) {
        super(message);
        this.code = code;
    }

    public ErrorCode code() {
        return code;
    }
}
