package dev.pomobros.room.domain;

/** Role of a participant. A room has exactly one {@link #HOST}, who controls the timer (SPEC §3.3, ADR 0017). */
public enum Role {
    HOST,
    MEMBER
}
