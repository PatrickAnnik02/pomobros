package dev.pomobros.room.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.pomobros.shared.error.DomainException;
import dev.pomobros.shared.error.ErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ExternalLinkTest {

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', textBlock = """
            https://discord.gg/abc123                  | https://discord.gg/abc123                  | discord.gg
            HTTPS://Meet.Google.com/abc-defg-hij       | https://meet.google.com/abc-defg-hij       | meet.google.com
            https://www.example.com/room?x=1#top       | https://www.example.com/room?x=1#top       | example.com
            https://example.com                        | https://example.com                        | example.com
            https://example.com:8443/call              | https://example.com:8443/call              | example.com
            https://example.com:443/call               | https://example.com/call                   | example.com
            https://bücher.example/kapitel             | https://xn--bcher-kva.example/kapitel      | xn--bcher-kva.example
            https://example.com/café                   | https://example.com/caf%C3%A9              | example.com
            https://[2001:DB8::1]:8443/                | https://[2001:db8::1]:8443/                | [2001:db8::1]
            """)
    void acceptsAbsoluteHttpsUrls_andStoresThemNormalized(String input, String url, String displayHost) {
        ExternalLink link = ExternalLink.parse(input);

        assertThat(link.url()).isEqualTo(url);
        assertThat(link.displayHost()).isEqualTo(displayHost);
    }

    @Test
    void lookAlikeCharactersInTheHost_areShownInPunycode() {
        String cyrillicA = Character.toString(0x0430);

        ExternalLink link = ExternalLink.parse("https://" + cyrillicA + "pple.com/login");

        assertThat(link.displayHost()).startsWith("xn--").isNotEqualTo("apple.com");
    }

    @Test
    void surroundingSpacesAreIgnored() {
        assertThat(ExternalLink.parse("  https://discord.gg/abc  ").url()).isEqualTo("https://discord.gg/abc");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(
            strings = {
                "http://discord.gg/abc",
                "javascript:alert(1)",
                "data:text/html,<script>alert(1)</script>",
                "ftp://example.com/file",
                "//example.com/path",
                "/relative/path",
                "example.com",
                "https:example.com",
                "https:///path-without-host",
                "https://discord.com@evil.example/",
                "https://user:pass@example.com/",
                "https://evil.example\\@discord.com/",
                "https://exa mple.com/",
                "https://example.com/with space",
                "https://%65vil.com/",
                "https://under_score.example/",
                "https://example.com:0/",
                "https://example.com:65536/",
                "https://example.com:port/",
                "https://[2001:db8::1/",
                "",
                "   "
            })
    void rejectsAnythingElse(String input) {
        assertThatThrownBy(() -> ExternalLink.parse(input)).isInstanceOfSatisfying(DomainException.class, e -> {
            assertThat(e.code()).isEqualTo(ErrorCode.INVALID_EXTERNAL_LINK);
            assertThat(e.field()).contains("externalLink");
        });
    }

    @ParameterizedTest(name = "U+{0}")
    @ValueSource(ints = {0x0000, 0x0009, 0x007F, 0x00A0, 0x200B, 0x202E, 0x2066, 0x2028, 0xFEFF})
    void rejectsControlFormatAndSpaceCharacters(int codePoint) {
        String link = "https://example.com/" + Character.toString(codePoint) + "gnp.exe";

        assertThatThrownBy(() -> ExternalLink.parse(link))
                .isInstanceOfSatisfying(
                        DomainException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.INVALID_EXTERNAL_LINK));
    }

    @Test
    void acceptsUpTo2048Characters() {
        String prefix = "https://example.com/";
        String atLimit = prefix + "a".repeat(ExternalLink.MAX_LENGTH - prefix.length());

        assertThat(ExternalLink.parse(atLimit).url()).hasSize(ExternalLink.MAX_LENGTH);
        assertThatThrownBy(() -> ExternalLink.parse(atLimit + "a")).isInstanceOf(DomainException.class);
    }

    @Test
    void rejectsLinksThatGrowPastTheLimitWhenNormalized() {
        String prefix = "https://example.com/";
        String accented = prefix + "é".repeat(ExternalLink.MAX_LENGTH - prefix.length());

        assertThatThrownBy(() -> ExternalLink.parse(accented)).isInstanceOf(DomainException.class);
    }

    @Test
    void linksAreEqualWhenTheirNormalizedUrlsAre() {
        assertThat(ExternalLink.parse("HTTPS://Discord.gg/abc"))
                .isEqualTo(ExternalLink.parse("https://discord.gg/abc"));
    }
}
