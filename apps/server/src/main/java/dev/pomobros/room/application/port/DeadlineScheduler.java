package dev.pomobros.room.application.port;

import dev.pomobros.shared.id.RoomId;
import java.time.Instant;

/**
 * Wakes a room up when something becomes due, such as the end of a phase (SPEC §5.2). A room has at most one pending
 * wake-up: scheduling replaces the previous one. A wake-up that runs late or for nothing is harmless, because the task
 * only applies what is due at that moment; cancelling is an optimization, not the guarantee.
 */
public interface DeadlineScheduler {

    void schedule(RoomId roomId, Instant at, Runnable task);

    void cancel(RoomId roomId);
}
