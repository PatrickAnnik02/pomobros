package dev.pomobros.room.domain;

import dev.pomobros.shared.error.DomainException;
import dev.pomobros.shared.error.ErrorCode;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Objects;

/**
 * A participant's nickname (SPEC §3.2): 1 to 24 characters (code points) after trimming and Unicode NFC normalization.
 * It rejects control characters, line and paragraph separators, and bidirectional controls, which could make a name
 * render reversed or break the layout.
 *
 * <p>Uniqueness within a room is checked through {@link #key()}, for the whole life of the room.
 *
 * @param value the normalized nickname, as displayed
 */
public record Nickname(String value) {

    public static final int MAX_LENGTH = 24;

    public Nickname {
        Objects.requireNonNull(value, "value");
        if (!value.equals(normalize(value))) {
            throw invalid("nickname must be trimmed and NFC-normalized; use Nickname.of");
        }
        int length = value.codePointCount(0, value.length());
        if (length < 1 || length > MAX_LENGTH) {
            throw invalid("nickname must have 1 to " + MAX_LENGTH + " characters");
        }
        if (value.codePoints().anyMatch(Nickname::isForbidden)) {
            throw invalid("nickname must not contain control characters or line separators");
        }
    }

    /** Normalizes text typed by a person, then validates it. */
    public static Nickname of(String text) {
        if (text == null) {
            throw invalid("nickname is missing");
        }
        return new Nickname(normalize(text));
    }

    /** Comparison key: the nickname in lower case ({@link Locale#ROOT}), so "Ana" and "ana" collide. */
    public NicknameKey key() {
        return new NicknameKey(value.toLowerCase(Locale.ROOT));
    }

    @Override
    public String toString() {
        return value;
    }

    private static String normalize(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFC).strip();
    }

    private static boolean isForbidden(int codePoint) {
        int type = Character.getType(codePoint);
        return type == Character.CONTROL
                || type == Character.LINE_SEPARATOR
                || type == Character.PARAGRAPH_SEPARATOR
                || isBidiControl(codePoint);
    }

    private static boolean isBidiControl(int codePoint) {
        return codePoint == 0x061C
                || codePoint == 0x200E
                || codePoint == 0x200F
                || (codePoint >= 0x202A && codePoint <= 0x202E)
                || (codePoint >= 0x2066 && codePoint <= 0x2069);
    }

    private static DomainException invalid(String message) {
        return new DomainException(ErrorCode.VALIDATION_FAILED, "nickname", message);
    }
}
