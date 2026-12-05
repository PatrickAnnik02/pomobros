package dev.pomobros.shared.id;

import dev.pomobros.shared.error.DomainException;
import dev.pomobros.shared.error.ErrorCode;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/** Validation shared by the identifiers, which are random UUIDs (version 4, RFC 9562). */
final class UuidV4 {

    private UuidV4() {}

    static UUID require(String field, UUID value) {
        Objects.requireNonNull(value, field);
        if (value.version() != 4 || value.variant() != 2) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, field, field + " must be a version 4 UUID");
        }
        return value;
    }

    /** Accepts only the canonical 36-character form, in any case; {@link UUID#fromString} alone is more lenient. */
    static UUID parse(String field, String text) {
        if (text == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, field, field + " is missing");
        }
        String lower = text.toLowerCase(Locale.ROOT);
        try {
            UUID uuid = UUID.fromString(lower);
            if (uuid.toString().equals(lower)) {
                return require(field, uuid);
            }
        } catch (IllegalArgumentException ignored) {
            // reported below
        }
        throw new DomainException(ErrorCode.VALIDATION_FAILED, field, field + " is not a canonical UUID");
    }
}
