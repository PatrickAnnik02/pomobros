package dev.pomobros.room.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The reconnect token is kept only as its SHA-256 (SPEC §3.2, ADR 0005). */
class TokenHashTest {

    @Test
    void hashesTheUtf8BytesOfTheToken_withSha256() {
        // Test vector of FIPS 180-2 for "abc".
        assertThat(TokenHash.of("abc").hex())
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void sameToken_sameHash_differentToken_differentHash() {
        assertThat(TokenHash.of("pbt_one")).isEqualTo(TokenHash.of("pbt_one"));
        assertThat(TokenHash.of("pbt_one")).isNotEqualTo(TokenHash.of("pbt_two"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015a",
                "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad0",
                "BA7816BF8F01CFEA414140DE5DAE2223B00361A396177A9CB410FF61F20015AD",
                "ga7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
            })
    void rejectsAnythingButSixtyFourLowerCaseHexDigits(String hex) {
        assertThatIllegalArgumentException().isThrownBy(() -> new TokenHash(hex));
    }
}
