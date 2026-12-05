package dev.pomobros.room.application;

import dev.pomobros.shared.id.RoomId;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * One lock per room (ADR 0008): commands, deadlines and, later, presence changes of a room run one at a time, and its
 * events are published in version order.
 */
final class RoomLocks {

    private final ConcurrentMap<RoomId, ReentrantLock> locks = new ConcurrentHashMap<>();

    <T> T withLock(RoomId roomId, Supplier<T> action) {
        ReentrantLock lock = locks.computeIfAbsent(roomId, id -> new ReentrantLock());
        lock.lock();
        try {
            return action.get();
        } finally {
            lock.unlock();
        }
    }

    boolean isHeldByCurrentThread(RoomId roomId) {
        ReentrantLock lock = locks.get(roomId);
        return lock != null && lock.isHeldByCurrentThread();
    }
}
