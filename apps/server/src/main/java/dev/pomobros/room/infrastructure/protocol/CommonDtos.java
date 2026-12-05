package dev.pomobros.room.infrastructure.protocol;

/**
 * Shared types of the contract ({@code common}, {@code timer} and {@code room} schemas of {@code packages/protocol}).
 * Hand-written records, checked against the JSON Schemas by the contract tests (ADR 0012).
 */
public final class CommonDtos {

    private CommonDtos() {}

    public record Settings(
            int planningMs,
            long focusMs,
            long shortBreakMs,
            long longBreakMs,
            int longBreakEvery,
            Integer targetCycles,
            boolean strict,
            ExternalLink externalLink) {}

    public record ExternalLink(String url, String displayHost) {}

    /** Settings chosen when creating a room: a missing field (null) takes its default. */
    public record SettingsInput(
            Integer planningMs,
            Long focusMs,
            Long shortBreakMs,
            Long longBreakMs,
            Integer longBreakEvery,
            Integer targetCycles,
            Boolean strict,
            String externalLink) {}

    public record Participant(String participantId, String nickname, String role, long joinedAtMs) {}

    public record TimerScope(String kind) {

        public static final TimerScope ROOM = new TimerScope("ROOM");
    }

    /** The timer in any state; the fields that do not apply to its status are null (SPEC §4.6). */
    public record Timer(
            TimerScope scope,
            String status,
            String phase,
            Integer cycle,
            long phaseSeq,
            Long startedAtMs,
            Long endsAtMs,
            Long durationMs,
            Long remainingMs) {}

    public record ModeState(String mode, Timer timer) {}
}
