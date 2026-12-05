package dev.pomobros.room.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.pomobros.shared.error.DomainException;
import dev.pomobros.shared.error.ErrorCode;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Invisible and look-alike characters are built from their code points: the formatter turns {@code \}{@code uXXXX}
 * escapes into literal characters, which would hide them in the source.
 */
class NicknameTest {

    private static final String COMBINING_ACUTE = Character.toString(0x0301);
    private static final String E_ACUTE = Character.toString(0x00E9);
    private static final String ROCKET = Character.toString(0x1F680);

    private static String withCodePoint(String before, int codePoint, String after) {
        return before + Character.toString(codePoint) + after;
    }

    @Test
    void isTrimmedAndNormalizedToNfc() {
        Nickname nickname = Nickname.of("  Jose" + COMBINING_ACUTE + " ");

        assertThat(nickname.value()).isEqualTo("Jos" + E_ACUTE);
    }

    @Test
    void keyIgnoresCaseAndUnicodeForm() {
        assertThat(Nickname.of("ANA").key()).isEqualTo(Nickname.of("ana").key());
        assertThat(Nickname.of("Jos" + E_ACUTE).key())
                .isEqualTo(Nickname.of("jose" + COMBINING_ACUTE).key());
        assertThat(Nickname.of("Ana").key()).isNotEqualTo(Nickname.of("Anna").key());
    }

    @Test
    void lengthIsCountedInCharactersNotUtf16Units() {
        assertThat(Nickname.of(ROCKET.repeat(Nickname.MAX_LENGTH)).value()).hasSize(2 * Nickname.MAX_LENGTH);
        assertRejected(ROCKET.repeat(Nickname.MAX_LENGTH + 1));
    }

    @Test
    void acceptsOneToTwentyFourCharacters() {
        assertThat(Nickname.of("A").value()).isEqualTo("A");
        assertThat(Nickname.of("x".repeat(24)).value()).hasSize(24);
        assertRejected("x".repeat(25));
    }

    static Stream<String> forbiddenNicknames() {
        return Stream.of(
                "",
                "   ",
                withCodePoint("Ana", 0x0000, ""),
                withCodePoint("Ana", 0x000A, "Beto"),
                withCodePoint("Ana", 0x0007, ""),
                withCodePoint("Ana", 0x2028, "Beto"),
                withCodePoint("", 0x202E, "anabeto"),
                withCodePoint("Ana", 0x2066, "x"),
                withCodePoint("Ana", 0x200F, ""),
                withCodePoint("Ana", 0x061C, ""));
    }

    @ParameterizedTest
    @MethodSource("forbiddenNicknames")
    void rejectsEmptyNamesControlCharactersSeparatorsAndBidiControls(String text) {
        assertRejected(text);
    }

    @Test
    void canonicalConstructorOnlyAcceptsNormalizedText() {
        assertThatThrownBy(() -> new Nickname(" Ana")).isInstanceOf(DomainException.class);
        assertThat(new Nickname("Ana")).isEqualTo(Nickname.of(" Ana "));
    }

    private static void assertRejected(String text) {
        assertThatThrownBy(() -> Nickname.of(text)).isInstanceOfSatisfying(DomainException.class, e -> {
            assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED);
            assertThat(e.field()).contains("nickname");
        });
    }
}
