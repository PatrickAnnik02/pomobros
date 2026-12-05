package dev.pomobros.room.domain.event;

import dev.pomobros.room.domain.timer.TimerSnapshot;

/** A change of the room timer. Every one carries the resulting timer (SPEC §4.6). */
public sealed interface TimerEvent extends DomainEvent
        permits PhaseChanged, TimerPaused, TimerResumed, TimerStopped, TimerFinished, TimerReset {

    TimerSnapshot timer();
}
