package dev.pomobros.room.infrastructure.scheduling;

import dev.pomobros.room.application.port.DeadlineScheduler;
import dev.pomobros.shared.id.RoomId;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ScheduledFuture;
import org.springframework.scheduling.TaskScheduler;

/**
 * {@link DeadlineScheduler} on Spring's {@link TaskScheduler} (SPEC §5.2). It keeps one pending task per room and
 * cancels the previous one when a room is rescheduled; a task that slips through anyway finds nothing due.
 */
public final class TaskSchedulerDeadlineScheduler implements DeadlineScheduler {

    private final TaskScheduler taskScheduler;
    private final ConcurrentMap<RoomId, ScheduledFuture<?>> pending = new ConcurrentHashMap<>();

    public TaskSchedulerDeadlineScheduler(TaskScheduler taskScheduler) {
        this.taskScheduler = taskScheduler;
    }

    @Override
    public void schedule(RoomId roomId, Instant at, Runnable task) {
        ScheduledFuture<?> future = taskScheduler.schedule(task, at);
        ScheduledFuture<?> previous = pending.put(roomId, future);
        if (previous != null) {
            previous.cancel(false);
        }
    }

    @Override
    public void cancel(RoomId roomId) {
        ScheduledFuture<?> previous = pending.remove(roomId);
        if (previous != null) {
            previous.cancel(false);
        }
    }
}
