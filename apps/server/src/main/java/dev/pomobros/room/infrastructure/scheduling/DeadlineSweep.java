package dev.pomobros.room.infrastructure.scheduling;

import dev.pomobros.room.application.RoomService;
import org.springframework.scheduling.annotation.Scheduled;

/** Safety net of SPEC §5.2: every few seconds, applies any deadline whose wake-up was lost. */
public final class DeadlineSweep {

    private final RoomService roomService;

    public DeadlineSweep(RoomService roomService) {
        this.roomService = roomService;
    }

    @Scheduled(fixedDelayString = "${pomobros.timer.sweep-interval:5s}")
    public void sweep() {
        roomService.sweep();
    }
}
