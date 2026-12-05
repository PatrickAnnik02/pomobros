package dev.pomobros.room.infrastructure.ws;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.event.EventListener;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

/**
 * The last {@value #PER_SESSION} {@code commandId}s of each STOMP session, so that a command sent twice is applied once
 * (SPEC §4.4). Forgotten when the session ends.
 */
public final class RecentCommands {

    static final int PER_SESSION = 256;

    private final Map<String, Map<String, Boolean>> bySession = new ConcurrentHashMap<>();

    /** Records the command; {@code false} if the session already sent one with the same id. */
    public boolean firstTime(String sessionId, String commandId) {
        Map<String, Boolean> recent = bySession.computeIfAbsent(sessionId, id -> new LinkedHashMap<>() {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                return size() > PER_SESSION;
            }
        });
        synchronized (recent) {
            return recent.putIfAbsent(commandId, Boolean.TRUE) == null;
        }
    }

    @EventListener
    public void forget(SessionDisconnectEvent event) {
        bySession.remove(event.getSessionId());
    }

    int sessions() {
        return bySession.size();
    }
}
