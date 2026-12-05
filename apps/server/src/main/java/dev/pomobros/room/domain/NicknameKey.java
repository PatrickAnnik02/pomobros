package dev.pomobros.room.domain;

import java.util.Objects;

/** Key that decides whether two nicknames are the same: NFC and lower case (SPEC §3.2). Built by {@link Nickname}. */
public record NicknameKey(String value) {

    public NicknameKey {
        Objects.requireNonNull(value, "value");
    }
}
