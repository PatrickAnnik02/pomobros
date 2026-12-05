package dev.pomobros.room.application.port;

import dev.pomobros.room.domain.TokenHash;
import java.util.Objects;

/** Issues reconnect tokens (ADR 0005): opaque, random, shown once to their owner and kept only as their hash. */
public interface TokenIssuer {

    IssuedToken issue();

    /** A new token and its hash. The token goes to the client; the room keeps the hash. */
    record IssuedToken(String token, TokenHash hash) {

        public IssuedToken {
            Objects.requireNonNull(token, "token");
            Objects.requireNonNull(hash, "hash");
        }

        @Override
        public String toString() {
            return "IssuedToken[hash=" + hash.hex() + "]";
        }
    }
}
