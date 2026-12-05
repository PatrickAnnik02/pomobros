package dev.pomobros.room.domain;

/** Kind of client a participant connects from; it decides whether a disconnection can count as abandonment (§3.4). */
public enum ClientKind {
    DESKTOP,
    MOBILE
}
