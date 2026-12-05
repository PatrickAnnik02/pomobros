package dev.pomobros.room.domain.mode;

/** The generic timer commands ({@code timer.*}, SPEC §4.5). All of them are reserved to the host. */
public sealed interface TimerCommand extends ModeCommand {

    @Override
    default boolean requiresHost() {
        return true;
    }

    record Start() implements TimerCommand {}

    record Pause() implements TimerCommand {}

    record Resume() implements TimerCommand {}

    /**
     * @param expectedPhaseSeq the {@code phaseSeq} of the phase the host meant to skip, so that a double click or a
     *     click right after an automatic transition does not skip two phases
     */
    record Skip(long expectedPhaseSeq) implements TimerCommand {}

    record Stop() implements TimerCommand {}

    record Reset() implements TimerCommand {}
}
