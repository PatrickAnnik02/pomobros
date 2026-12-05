package dev.pomobros.room.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.pomobros.shared.error.DomainException;
import dev.pomobros.shared.error.ErrorCode;
import java.util.HashSet;
import java.util.Set;
import java.util.SplittableRandom;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class RoomCodeTest {

    @Test
    void alphabetIsCrockfordBase32WithoutILOU() {
        assertThat(RoomCode.ALPHABET).hasSize(32).doesNotContain("I", "L", "O", "U");
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({"K7M2QX,K7M2QX", "k7m2qx,K7M2QX", "' k7m2qx ',K7M2QX", "OIL0AB,0110AB", "o0il1a,00111A"})
    void parse_ignoresCaseAndSpaces_andDecodesLookAlikeLetters(String typed, String canonical) {
        assertThat(RoomCode.parse(typed).value()).isEqualTo(canonical);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "K7M2Q", "K7M2QXZ", "K7M2QU", "K7-M2Q", "K7M2Q!", "ÄBCDEF"})
    void parse_rejectsWrongLengthOrCharacters(String typed) {
        assertThatThrownBy(() -> RoomCode.parse(typed))
                .isInstanceOfSatisfying(
                        DomainException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }

    @Test
    void generate_usesEveryCharacterOfTheAlphabet() {
        SplittableRandom random = new SplittableRandom(42);
        Set<Character> seen = new HashSet<>();

        for (int i = 0; i < 1_000; i++) {
            RoomCode.generate(random).value().chars().forEach(c -> seen.add((char) c));
        }

        assertThat(seen).hasSize(32);
    }

    @Property(tries = 200)
    void generatedCodesParseBackToThemselves(@ForAll long seed) {
        RoomCode code = RoomCode.generate(new SplittableRandom(seed));

        assertThat(RoomCode.parse(code.value().toLowerCase())).isEqualTo(code);
    }
}
