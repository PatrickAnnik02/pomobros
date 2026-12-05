package dev.pomobros.room.domain.timer;

/** A phase of a cycle (SPEC §3.1). {@link #PLANNING} only exists when the plan has a planning window. */
public enum Phase {
    PLANNING,
    FOCUS,
    SHORT_BREAK,
    LONG_BREAK
}
