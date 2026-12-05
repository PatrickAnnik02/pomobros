package dev.pomobros.room.infrastructure.config;

import dev.pomobros.room.application.RoomService;
import dev.pomobros.room.application.port.DeadlineScheduler;
import dev.pomobros.room.application.port.RoomEventPublisher;
import dev.pomobros.room.application.port.RoomRepository;
import dev.pomobros.room.application.port.TokenIssuer;
import dev.pomobros.room.domain.DurationLimits;
import dev.pomobros.room.domain.RoomRules;
import dev.pomobros.room.infrastructure.persistence.InMemoryRoomRepository;
import dev.pomobros.room.infrastructure.scheduling.DeadlineSweep;
import dev.pomobros.room.infrastructure.scheduling.TaskSchedulerDeadlineScheduler;
import dev.pomobros.room.infrastructure.token.SecureRandomTokenIssuer;
import java.security.SecureRandom;
import java.time.InstantSource;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.SimpleAsyncTaskScheduler;

/** Wires the room use cases with their adapters (ADR 0007). */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@EnableConfigurationProperties(PomobrosProperties.class)
public class RoomConfiguration {

    /** The only place that reads the system clock (SPEC §7.2); tests replace this bean. */
    @Bean
    InstantSource instantSource() {
        return InstantSource.system();
    }

    @Bean
    SecureRandom secureRandom() {
        return new SecureRandom();
    }

    @Bean
    RoomRepository roomRepository() {
        return new InMemoryRoomRepository();
    }

    /**
     * The scheduler of deadlines, the sweep and the broker's heart-beats, on virtual threads (ADR 0009). Declared here
     * because the STOMP configuration defines its own {@code messageBrokerTaskScheduler}, which turns off Boot's.
     */
    @Bean
    SimpleAsyncTaskScheduler taskScheduler() {
        SimpleAsyncTaskScheduler scheduler = new SimpleAsyncTaskScheduler();
        scheduler.setThreadNamePrefix("pomobros-scheduler-");
        scheduler.setVirtualThreads(true);
        return scheduler;
    }

    @Bean
    DeadlineScheduler deadlineScheduler(@Qualifier("taskScheduler") TaskScheduler taskScheduler) {
        return new TaskSchedulerDeadlineScheduler(taskScheduler);
    }

    @Bean
    TokenIssuer tokenIssuer(SecureRandom secureRandom) {
        return new SecureRandomTokenIssuer(secureRandom);
    }

    @Bean
    RoomService roomService(
            RoomRepository roomRepository,
            DeadlineScheduler deadlineScheduler,
            RoomEventPublisher roomEventPublisher,
            TokenIssuer tokenIssuer,
            InstantSource instantSource,
            SecureRandom secureRandom,
            PomobrosProperties properties) {
        DurationLimits limits = properties.timer().allowShortDurations()
                ? DurationLimits.SHORT_DURATIONS_ALLOWED
                : DurationLimits.STANDARD;
        return new RoomService(
                roomRepository,
                deadlineScheduler,
                roomEventPublisher,
                tokenIssuer,
                instantSource,
                secureRandom,
                new RoomRules(properties.room().capacity()),
                limits);
    }

    @Bean
    DeadlineSweep deadlineSweep(RoomService roomService) {
        return new DeadlineSweep(roomService);
    }
}
