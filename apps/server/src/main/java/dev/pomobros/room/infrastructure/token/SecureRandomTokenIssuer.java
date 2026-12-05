package dev.pomobros.room.infrastructure.token;

import dev.pomobros.room.application.port.TokenIssuer;
import dev.pomobros.room.domain.TokenHash;
import java.security.SecureRandom;
import java.util.Base64;

/** Reconnect tokens of ADR 0005: {@code pbt_} followed by 256 random bits in base64url (43 characters). */
public final class SecureRandomTokenIssuer implements TokenIssuer {

    static final String PREFIX = "pbt_";
    private static final int RANDOM_BYTES = 32;

    private final SecureRandom random;

    public SecureRandomTokenIssuer(SecureRandom random) {
        this.random = random;
    }

    @Override
    public IssuedToken issue() {
        byte[] bytes = new byte[RANDOM_BYTES];
        random.nextBytes(bytes);
        String token = PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        return new IssuedToken(token, TokenHash.of(token));
    }
}
