package dev.pomobros.room.domain.mode;

/** Immutable picture of a room mode, safe to read outside the room's lock. */
public sealed interface ModeSnapshot permits SynchronousModeSnapshot {}
