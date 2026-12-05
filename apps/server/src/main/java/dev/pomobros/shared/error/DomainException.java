package dev.pomobros.shared.error;

import java.util.Objects;
import java.util.Optional;

/**
 * A command or value rejected by a domain rule. It carries a stable {@link ErrorCode} for the client and, for
 * validation errors, the field it refers to, named as in SPEC §3.2 (for example {@code focusMs}); adapters map it to
 * their own paths. The message is in English and meant for developers (ADR 0016). Rejections never leave the aggregate
 * half-modified.
 */
public final class DomainException extends RuntimeException {

    private final ErrorCode code;
    private final String field;

    public DomainException(ErrorCode code, String message) {
        this(code, null, message);
    }

    public DomainException(ErrorCode code, String field, String message) {
        super(message);
        this.code = Objects.requireNonNull(code, "code");
        this.field = field;
    }

    public ErrorCode code() {
        return code;
    }

    public Optional<String> field() {
        return Optional.ofNullable(field);
    }
}
