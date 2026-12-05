package dev.pomobros;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * No source file may contain invisible control characters ("Trojan Source", CVE-2021-42574): bidirectional controls,
 * zero-width characters, line separators or other C0/C1 controls. They make code read differently from how it compiles.
 * The formatter turns {@code \}{@code uXXXX} escapes into literal characters, so tests build such characters with
 * {@code Character.toString(codePoint)}.
 */
class SourceHygieneTest {

    private static final Path SOURCES = Path.of("src");

    @Test
    void sourcesContainNoInvisibleControlCharacters() throws IOException {
        List<String> offenders;
        try (Stream<Path> files = Files.walk(SOURCES)) {
            offenders = files.filter(Files::isRegularFile)
                    .filter(SourceHygieneTest::isText)
                    .flatMap(SourceHygieneTest::invisibleCharacters)
                    .toList();
        }

        assertThat(offenders).as("invisible control characters in sources").isEmpty();
    }

    private static boolean isText(Path file) {
        String name = file.getFileName().toString();
        return name.endsWith(".java")
                || name.endsWith(".yml")
                || name.endsWith(".yaml")
                || name.endsWith(".properties");
    }

    private static Stream<String> invisibleCharacters(Path file) {
        String content;
        try {
            content = Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return content.codePoints()
                .filter(SourceHygieneTest::isInvisibleControl)
                .distinct()
                .mapToObj(codePoint -> file + ": U+" + String.format("%04X", codePoint));
    }

    private static boolean isInvisibleControl(int codePoint) {
        boolean allowedWhitespace = codePoint == '\n' || codePoint == '\r' || codePoint == '\t';
        return (Character.isISOControl(codePoint) && !allowedWhitespace)
                || codePoint == 0x061C
                || (codePoint >= 0x200B && codePoint <= 0x200F)
                || (codePoint >= 0x2028 && codePoint <= 0x202E)
                || (codePoint >= 0x2066 && codePoint <= 0x2069)
                || codePoint == 0xFEFF;
    }
}
