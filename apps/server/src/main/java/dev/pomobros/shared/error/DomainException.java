package dev.pomobros.shared.error;

import java.util.Objects;

/**
 * A command rejected by a domain rule. It carries a stable {@link ErrorCode} for the client; the message is in English
 * and meant for developers (ADR 0016). Rejections never leave the aggregate half-modified.
 */
public final class DomainException extends RuntimeException {

    private final ErrorCode code;

    public DomainException(ErrorCode code, String message) {
        super(message);
        this.code = Objects.requireNonNull(code, "code");
    }

    public ErrorCode code() {
        return code;
    }
}
