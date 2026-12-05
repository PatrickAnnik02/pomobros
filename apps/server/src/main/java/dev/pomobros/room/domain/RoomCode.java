package dev.pomobros.room.domain;

import dev.pomobros.shared.error.DomainException;
import dev.pomobros.shared.error.ErrorCode;
import java.util.Locale;
import java.util.Objects;
import java.util.random.RandomGenerator;

/**
 * Short code to join a room (SPEC §3.2): 6 characters of Crockford Base32, the digits and letters without {@code I L O
 * U}. Uniqueness among live rooms is the repository's job.
 *
 * @param value the canonical, upper-case code
 */
public record RoomCode(String value) {

    public static final String ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
    public static final int LENGTH = 6;

    public RoomCode {
        Objects.requireNonNull(value, "value");
        if (value.length() != LENGTH || !value.chars().allMatch(c -> ALPHABET.indexOf(c) >= 0)) {
            throw new DomainException(
                    ErrorCode.VALIDATION_FAILED, "code", "code must be 6 Crockford Base32 characters: " + value);
        }
    }

    /**
     * Reads a code typed by a person: ignores case and surrounding spaces, and decodes the look-alike letters as
     * Crockford Base32 does ({@code O} is {@code 0}; {@code I} and {@code L} are {@code 1}).
     */
    public static RoomCode parse(String text) {
        if (text == null) {
            throw new DomainException(ErrorCode.VALIDATION_FAILED, "code", "code is missing");
        }
        String canonical = text.strip()
                .toUpperCase(Locale.ROOT)
                .replace('O', '0')
                .replace('I', '1')
                .replace('L', '1');
        return new RoomCode(canonical);
    }

    /** A random code; production passes a cryptographically strong generator so codes cannot be guessed. */
    public static RoomCode generate(RandomGenerator random) {
        Objects.requireNonNull(random, "random");
        StringBuilder code = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return new RoomCode(code.toString());
    }

    @Override
    public String toString() {
        return value;
    }
}
