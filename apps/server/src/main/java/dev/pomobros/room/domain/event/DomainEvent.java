package dev.pomobros.room.domain.event;

/**
 * Something observable that happened in a room (SPEC §3.5). Events do not carry the room version: the room stamps each
 * one with it in a {@link RoomEvent}. Infrastructure turns them into STOMP messages (SPEC §4.6).
 */
public sealed interface DomainEvent permits ParticipantJoined, TimerEvent {}
