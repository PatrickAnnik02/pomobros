package dev.pomobros.room.domain;

/**
 * Domain constants that are the same for every room but configurable for the whole service (SPEC §3.2, "Constantes de
 * dominio"). The application builds them from its configuration; rooms do not change them.
 *
 * @param capacity maximum number of participants of a room
 */
public record RoomRules(int capacity) {

    public static final int DEFAULT_CAPACITY = 16;

    public RoomRules {
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity must be at least 1: " + capacity);
        }
    }

    public static RoomRules defaults() {
        return new RoomRules(DEFAULT_CAPACITY);
    }
}
