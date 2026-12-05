package dev.pomobros.room.domain;

import dev.pomobros.shared.error.DomainException;
import dev.pomobros.shared.error.ErrorCode;
import java.net.IDN;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Objects;

/**
 * The room's optional link to an external call or chat (SPEC §3.2, ADR 0021). Only absolute {@code https} URLs with a
 * host and without credentials are accepted.
 *
 * <p>The URL is stored normalized: lower-case scheme and host, the host in ASCII (internationalized names in Punycode,
 * so look-alike characters cannot imitate another domain) and non-ASCII characters of path, query and fragment
 * percent-encoded. Whether the destination exists is not checked.
 */
public final class ExternalLink {

    public static final int MAX_LENGTH = 2048;

    private final String url;
    private final String host;

    private ExternalLink(String url, String host) {
        this.url = url;
        this.host = host;
    }

    /** Validates and normalizes a URL typed by a person. Surrounding spaces are ignored. */
    public static ExternalLink parse(String text) {
        if (text == null) {
            throw invalid("the link is missing");
        }
        String raw = text.strip();
        if (raw.isEmpty()) {
            throw invalid("the link is empty");
        }
        if (raw.length() > MAX_LENGTH) {
            throw invalid("the link is longer than " + MAX_LENGTH + " characters");
        }
        if (raw.codePoints().anyMatch(ExternalLink::isForbidden)) {
            throw invalid("the link contains spaces or control characters");
        }

        URI uri = toUri(raw);
        if (!uri.isAbsolute() || uri.isOpaque() || !"https".equalsIgnoreCase(uri.getScheme())) {
            throw invalid("only absolute https URLs are accepted");
        }
        String authority = uri.getRawAuthority();
        if (authority == null || authority.isEmpty()) {
            throw invalid("the link has no host");
        }
        if (authority.contains("@")) {
            throw invalid("the link must not contain credentials");
        }

        HostAndPort hostAndPort = HostAndPort.parse(authority);
        StringBuilder normalized = new StringBuilder("https://").append(hostAndPort.host());
        if (hostAndPort.port() != null) {
            normalized.append(':').append(hostAndPort.port());
        }
        normalized.append(Objects.requireNonNullElse(uri.getRawPath(), ""));
        if (uri.getRawQuery() != null) {
            normalized.append('?').append(uri.getRawQuery());
        }
        if (uri.getRawFragment() != null) {
            normalized.append('#').append(uri.getRawFragment());
        }

        String ascii = toUri(normalized.toString()).toASCIIString();
        if (ascii.length() > MAX_LENGTH) {
            throw invalid("the normalized link is longer than " + MAX_LENGTH + " characters");
        }
        return new ExternalLink(ascii, hostAndPort.host());
    }

    /** The normalized URL, ready to be opened as is. */
    public String url() {
        return url;
    }

    /** The host in ASCII, without a leading {@code www.}: what the UI highlights (SPEC §5.5). */
    public String displayHost() {
        return host.startsWith("www.") ? host.substring(4) : host;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ExternalLink that && url.equals(that.url);
    }

    @Override
    public int hashCode() {
        return url.hashCode();
    }

    @Override
    public String toString() {
        return url;
    }

    private record HostAndPort(String host, Integer port) {

        static HostAndPort parse(String authority) {
            String host;
            String port = null;
            if (authority.startsWith("[")) {
                int end = authority.indexOf(']');
                if (end < 0) {
                    throw invalid("the link has a malformed IPv6 host");
                }
                host = authority.substring(0, end + 1).toLowerCase(Locale.ROOT);
                String rest = authority.substring(end + 1);
                if (!rest.isEmpty()) {
                    if (!rest.startsWith(":")) {
                        throw invalid("the link has a malformed host");
                    }
                    port = rest.substring(1);
                }
            } else {
                int colon = authority.lastIndexOf(':');
                host = colon < 0 ? authority : authority.substring(0, colon);
                port = colon < 0 ? null : authority.substring(colon + 1);
                host = toAsciiHost(host);
            }
            return new HostAndPort(host, port == null ? null : toPort(port));
        }

        private static String toAsciiHost(String host) {
            if (host.isEmpty()) {
                throw invalid("the link has no host");
            }
            try {
                return IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES).toLowerCase(Locale.ROOT);
            } catch (IllegalArgumentException e) {
                throw invalid("the link has an invalid host");
            }
        }

        private static Integer toPort(String port) {
            if (port.isEmpty() || port.length() > 5 || !port.chars().allMatch(c -> c >= '0' && c <= '9')) {
                throw invalid("the link has an invalid port");
            }
            int value = Integer.parseInt(port);
            if (value < 1 || value > 65_535) {
                throw invalid("the link has an invalid port");
            }
            return value == 443 ? null : value;
        }
    }

    private static URI toUri(String text) {
        try {
            return new URI(text);
        } catch (URISyntaxException e) {
            throw invalid("the link is not a valid URL");
        }
    }

    private static boolean isForbidden(int codePoint) {
        return Character.isISOControl(codePoint)
                || Character.isWhitespace(codePoint)
                || Character.isSpaceChar(codePoint)
                || Character.getType(codePoint) == Character.FORMAT;
    }

    private static DomainException invalid(String message) {
        return new DomainException(ErrorCode.INVALID_EXTERNAL_LINK, "externalLink", message);
    }
}
