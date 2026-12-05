package dev.pomobros.room.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

/**
 * SHA-256 of a participant's reconnect token (SPEC §3.2, ADR 0005). The token itself is never stored: the room keeps
 * this hash and finds the participant by hashing the token a client presents.
 *
 * @param hex the hash as 64 lower-case hexadecimal characters
 */
public record TokenHash(String hex) {

    private static final int HEX_LENGTH = 64;

    public TokenHash {
        Objects.requireNonNull(hex, "hex");
        if (hex.length() != HEX_LENGTH || !hex.chars().allMatch(TokenHash::isLowerHexDigit)) {
            throw new IllegalArgumentException("a token hash is 64 lower-case hexadecimal characters");
        }
    }

    /** Hashes a token (its UTF-8 bytes). */
    public static TokenHash of(String token) {
        Objects.requireNonNull(token, "token");
        return new TokenHash(HexFormat.of().formatHex(sha256().digest(token.getBytes(StandardCharsets.UTF_8))));
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("every Java platform must support SHA-256", e);
        }
    }

    private static boolean isLowerHexDigit(int c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f');
    }
}
