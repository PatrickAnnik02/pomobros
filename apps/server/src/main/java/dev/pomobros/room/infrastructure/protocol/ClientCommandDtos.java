package dev.pomobros.room.infrastructure.protocol;

import tools.jackson.databind.JsonNode;

/**
 * Bodies of the client commands ({@code ws/client-commands} schema). The envelope is read first, so that a rejection
 * can name the command even if its payload is invalid.
 */
public final class ClientCommandDtos {

    private ClientCommandDtos() {}

    public record CommandEnvelope(String commandId, JsonNode payload) {}

    public record EmptyPayload() {}

    public record TimerSkipPayload(Long expectedPhaseSeq) {}

    public record TimePingPayload(Long pingId) {}
}
