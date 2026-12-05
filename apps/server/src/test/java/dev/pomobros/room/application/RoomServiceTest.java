package dev.pomobros.room.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.pomobros.room.application.port.DeadlineScheduler;
import dev.pomobros.room.application.port.RoomEventPublisher;
import dev.pomobros.room.application.port.RoomRepository;
import dev.pomobros.room.application.port.TokenIssuer;
import dev.pomobros.room.domain.DurationLimits;
import dev.pomobros.room.domain.Nickname;
import dev.pomobros.room.domain.Room;
import dev.pomobros.room.domain.RoomCode;
import dev.pomobros.room.domain.RoomRules;
import dev.pomobros.room.domain.RoomSettings;
import dev.pomobros.room.domain.RoomSnapshot;
import dev.pomobros.room.domain.TokenHash;
import dev.pomobros.room.domain.event.ParticipantJoined;
import dev.pomobros.room.domain.event.PhaseChanged;
import dev.pomobros.room.domain.event.RoomEvent;
import dev.pomobros.room.domain.event.TimerPaused;
import dev.pomobros.room.domain.event.TimerStopped;
import dev.pomobros.room.domain.mode.SynchronousModeSnapshot;
import dev.pomobros.room.domain.mode.TimerCommand;
import dev.pomobros.room.domain.timer.Phase;
import dev.pomobros.room.domain.timer.TimerState;
import dev.pomobros.room.domain.timer.TransitionCause;
import dev.pomobros.shared.error.DomainException;
import dev.pomobros.shared.error.ErrorCode;
import dev.pomobros.shared.id.RoomId;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.random.RandomGenerator;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Use cases of a room (SPEC §2, §5.2): every change runs under the room's lock, catches up first, publishes in version
 * order and schedules the next wake-up.
 */
class RoomServiceTest {

    private static final Instant T0 = Instant.parse("2026-12-05T10:00:00Z");
    private static final Duration PLANNING = RoomSettings.defaults().planning();

    private final FakeClock clock = new FakeClock(T0);
    private final FakeRepository repository = new FakeRepository();
    private final ManualScheduler scheduler = new ManualScheduler();
    private final CapturingPublisher publisher = new CapturingPublisher();
    private final CountingTokens tokens = new CountingTokens();
    private RoomService service;

    @BeforeEach
    void setUp() {
        service = service(new Random(42), DurationLimits.STANDARD, RoomRules.defaults());
    }

    private RoomService service(RandomGenerator random, DurationLimits limits, RoomRules rules) {
        RoomService created = new RoomService(repository, scheduler, publisher, tokens, clock, random, rules, limits);
        publisher.services.add(created);
        return created;
    }

    private RoomAccess createRoom() {
        return service.createRoom(Nickname.of("Ana"), RoomSettings.defaults());
    }

    private static void assertRejected(ThrowingCallable call, ErrorCode code) {
        assertThatThrownBy(call)
                .isInstanceOfSatisfying(
                        DomainException.class, e -> assertThat(e.code()).isEqualTo(code));
    }

    private static TimerState timerState(RoomSnapshot snapshot) {
        return ((SynchronousModeSnapshot) snapshot.mode()).timer().state();
    }

    // --- creation and joining ---

    @Test
    void createRoom_storesTheRoomWithItsCreatorAsHost_andReturnsTheirToken() {
        RoomAccess access = createRoom();

        RoomSnapshot room = service.snapshot(access.roomId());
        assertThat(room.code()).isEqualTo(access.code());
        assertThat(room.hostId()).isEqualTo(access.participantId());
        assertThat(room.version()).isZero();
        assertThat(service.authenticate(access.roomId(), access.reconnectToken()))
                .isEqualTo(access.participantId());
        assertThat(publisher.events()).isEmpty();
        assertThat(scheduler.pending()).isEmpty();
    }

    @Test
    void createRoom_retriesWithAnotherCode_whenTheCodeIsTaken() {
        RoomAccess first = createRoom();
        RoomService sameCodes = service(new Random(42), DurationLimits.STANDARD, RoomRules.defaults());

        RoomAccess second = sameCodes.createRoom(Nickname.of("Beto"), RoomSettings.defaults());

        assertThat(second.code()).isNotEqualTo(first.code());
        assertThat(repository.addAttempts).isEqualTo(3);
    }

    @Test
    void createRoom_givesUp_whenEveryCodeIsTaken() {
        RandomGenerator alwaysZero = () -> 0L;
        RoomService constant = service(alwaysZero, DurationLimits.STANDARD, RoomRules.defaults());
        constant.createRoom(Nickname.of("Ana"), RoomSettings.defaults());

        assertThatIllegalStateException()
                .isThrownBy(() -> constant.createRoom(Nickname.of("Beto"), RoomSettings.defaults()));
        assertThat(repository.addAttempts).isEqualTo(1 + RoomService.CODE_ATTEMPTS);
    }

    @Test
    void createRoom_rejectsDurationsBelowTheStandardMinimum_unlessShortDurationsAreAllowed() {
        RoomSettings short_ = new RoomSettings(
                Duration.ZERO,
                Duration.ofSeconds(2),
                Duration.ofSeconds(1),
                Duration.ofSeconds(1),
                4,
                OptionalInt.empty(),
                false,
                Optional.empty());

        assertRejected(() -> service.createRoom(Nickname.of("Ana"), short_), ErrorCode.VALIDATION_FAILED);
        assertThat(repository.byId).isEmpty();

        RoomService dev = service(new Random(1), DurationLimits.SHORT_DURATIONS_ALLOWED, RoomRules.defaults());
        RoomAccess access = dev.createRoom(Nickname.of("Ana"), short_);
        assertThat(dev.snapshot(access.roomId()).settings()).isEqualTo(short_);
    }

    @Test
    void join_addsAMember_andPublishesParticipantJoined() {
        RoomAccess host = createRoom();

        RoomAccess beto = service.join(host.code(), Nickname.of("Beto"));

        assertThat(beto.roomId()).isEqualTo(host.roomId());
        assertThat(beto.reconnectToken()).isNotEqualTo(host.reconnectToken());
        assertThat(service.authenticate(host.roomId(), beto.reconnectToken())).isEqualTo(beto.participantId());
        assertThat(publisher.events())
                .singleElement()
                .satisfies(e -> assertThat(e.version()).isEqualTo(1))
                .extracting(RoomEvent::event)
                .isInstanceOfSatisfying(
                        ParticipantJoined.class,
                        j -> assertThat(j.participantId()).isEqualTo(beto.participantId()));
    }

    @Test
    void join_rejectsAnUnknownCode_aTakenNickname_andAFullRoom() {
        RoomAccess host = createRoom();
        RoomService small = service(new Random(7), DurationLimits.STANDARD, new RoomRules(2));
        RoomAccess smallHost = small.createRoom(Nickname.of("Ana"), RoomSettings.defaults());
        small.join(smallHost.code(), Nickname.of("Beto"));

        assertRejected(() -> service.join(RoomCode.parse("ZZZZZZ"), Nickname.of("Beto")), ErrorCode.ROOM_NOT_FOUND);
        assertRejected(() -> service.join(host.code(), Nickname.of("ana")), ErrorCode.NICKNAME_TAKEN);
        assertRejected(() -> small.join(smallHost.code(), Nickname.of("Caro")), ErrorCode.ROOM_FULL);
    }

    @Test
    void authenticate_rejectsATokenOfAnotherRoom_andAnUnknownRoom() {
        RoomAccess first = createRoom();
        RoomAccess second = createRoom();

        assertRejected(() -> service.authenticate(first.roomId(), second.reconnectToken()), ErrorCode.INVALID_TOKEN);
        assertRejected(
                () -> service.authenticate(new RoomId(UUID.randomUUID()), first.reconnectToken()),
                ErrorCode.ROOM_NOT_FOUND);
    }

    // --- commands, deadlines and catch-up ---

    @Test
    void start_publishesPhaseChanged_andSchedulesThePhaseDeadline() {
        RoomAccess host = createRoom();

        service.handle(host.roomId(), host.participantId(), new TimerCommand.Start());

        assertThat(publisher.events())
                .singleElement()
                .extracting(RoomEvent::event)
                .isInstanceOfSatisfying(
                        PhaseChanged.class, c -> assertThat(c.cause()).isEqualTo(TransitionCause.START));
        assertThat(scheduler.deadlineOf(host.roomId())).contains(T0.plus(PLANNING));
    }

    @Test
    void scheduledWakeUp_advancesThePhase_atItsDeadline() {
        RoomAccess host = createRoom();
        service.handle(host.roomId(), host.participantId(), new TimerCommand.Start());
        publisher.clear();

        clock.set(T0.plus(PLANNING));
        scheduler.fire(host.roomId());

        assertThat(publisher.events())
                .singleElement()
                .extracting(RoomEvent::event)
                .isInstanceOfSatisfying(PhaseChanged.class, c -> {
                    assertThat(c.cause()).isEqualTo(TransitionCause.DEADLINE);
                    assertThat(c.timer().state())
                            .isInstanceOfSatisfying(
                                    TimerState.Running.class,
                                    r -> assertThat(r.phase()).isEqualTo(Phase.FOCUS));
                });
        assertThat(scheduler.deadlineOf(host.roomId()))
                .contains(T0.plus(PLANNING).plus(RoomSettings.defaults().focus()));
    }

    @Test
    void aLateCommand_catchesUpFirst_andPublishesTheCatchUpEvenWhenTheCommandIsRejected() {
        RoomAccess host = createRoom();
        RoomAccess beto = service.join(host.code(), Nickname.of("Beto"));
        service.handle(host.roomId(), host.participantId(), new TimerCommand.Start());
        publisher.clear();
        clock.set(T0.plus(PLANNING).plusSeconds(1)); // the wake-up was lost

        assertRejected(
                () -> service.handle(host.roomId(), beto.participantId(), new TimerCommand.Pause()),
                ErrorCode.NOT_HOST);

        assertThat(publisher.events())
                .singleElement()
                .extracting(RoomEvent::event)
                .isInstanceOfSatisfying(
                        PhaseChanged.class, c -> assertThat(c.cause()).isEqualTo(TransitionCause.DEADLINE));
        assertThat(scheduler.deadlineOf(host.roomId()))
                .contains(T0.plus(PLANNING).plus(RoomSettings.defaults().focus()));
    }

    @Test
    void catchUpEvents_precedeTheCommandsEvents_inVersionOrder() {
        RoomAccess host = createRoom();
        service.handle(host.roomId(), host.participantId(), new TimerCommand.Start());
        publisher.clear();
        clock.set(T0.plus(PLANNING).plusSeconds(1));

        service.handle(host.roomId(), host.participantId(), new TimerCommand.Pause());

        assertThat(publisher.events())
                .extracting(RoomEvent::event)
                .satisfiesExactly(
                        first -> assertThat(first).isInstanceOf(PhaseChanged.class),
                        second -> assertThat(second).isInstanceOf(TimerPaused.class));
        assertThat(publisher.events()).extracting(RoomEvent::version).containsExactly(2L, 3L);
    }

    @Test
    void pause_and_stop_cancelTheWakeUp() {
        RoomAccess host = createRoom();
        service.handle(host.roomId(), host.participantId(), new TimerCommand.Start());

        service.handle(host.roomId(), host.participantId(), new TimerCommand.Pause());
        assertThat(scheduler.deadlineOf(host.roomId())).isEmpty();

        service.handle(host.roomId(), host.participantId(), new TimerCommand.Resume());
        assertThat(scheduler.deadlineOf(host.roomId())).contains(T0.plus(PLANNING));

        service.handle(host.roomId(), host.participantId(), new TimerCommand.Stop());
        assertThat(scheduler.deadlineOf(host.roomId())).isEmpty();
        assertThat(publisher.events().getLast().event()).isInstanceOf(TimerStopped.class);
    }

    @Test
    void readingARoom_appliesWhatIsDue() {
        RoomAccess host = createRoom();
        service.handle(host.roomId(), host.participantId(), new TimerCommand.Start());
        clock.set(T0.plus(PLANNING));

        assertThat(service.currentVersion(host.roomId())).isEqualTo(2);
        assertThat(timerState(service.snapshot(host.roomId())))
                .isInstanceOfSatisfying(
                        TimerState.Running.class, r -> assertThat(r.phase()).isEqualTo(Phase.FOCUS));
    }

    @Test
    void sendSnapshot_handsTheSnapshotOver_whileTheRoomIsLocked() {
        RoomAccess host = createRoom();
        List<Boolean> lockedDuringSend = new ArrayList<>();

        service.sendSnapshot(
                host.roomId(), snapshot -> lockedDuringSend.add(service.isLockedByCurrentThread(host.roomId())));

        assertThat(lockedDuringSend).containsExactly(true);
        assertThat(service.isLockedByCurrentThread(host.roomId())).isFalse();
    }

    @Test
    void advance_ignoresARoomThatIsGone() {
        service.advance(new RoomId(UUID.randomUUID()));

        assertThat(publisher.events()).isEmpty();
    }

    @Test
    void sweep_advancesOnlyTheRoomsWithSomethingDue() {
        RoomAccess due = createRoom();
        RoomAccess notDue = createRoom();
        RoomAccess idle = createRoom();
        service.handle(due.roomId(), due.participantId(), new TimerCommand.Start());
        clock.set(T0.plusSeconds(10));
        service.handle(notDue.roomId(), notDue.participantId(), new TimerCommand.Start());
        publisher.clear();
        clock.set(T0.plus(PLANNING)); // both wake-ups were lost; only the first deadline has passed

        service.sweep();

        assertThat(publisher.published).containsOnlyKeys(due.roomId());
        assertThat(service.currentVersion(notDue.roomId())).isEqualTo(1);
        assertThat(service.currentVersion(idle.roomId())).isZero();
    }

    @Test
    void concurrentCommands_produceContiguousVersions_publishedInOrder() throws Exception {
        RoomAccess host = createRoom();
        int threads = 8;
        int perThread = 50;
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int t = 0; t < threads; t++) {
                futures.add(executor.submit(() -> {
                    start.await();
                    for (int i = 0; i < perThread; i++) {
                        try {
                            service.handle(host.roomId(), host.participantId(), new TimerCommand.Start());
                        } catch (DomainException rejected) {
                            // the timer is already running
                        }
                        try {
                            service.handle(host.roomId(), host.participantId(), new TimerCommand.Stop());
                        } catch (DomainException rejected) {
                            // the timer is already stopped
                        }
                    }
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> future : futures) {
                future.get();
            }
        }

        List<Long> versions =
                publisher.events().stream().map(RoomEvent::version).toList();
        assertThat(versions).isNotEmpty();
        for (int i = 0; i < versions.size(); i++) {
            assertThat(versions.get(i)).isEqualTo(i + 1L);
        }
        assertThat(service.currentVersion(host.roomId())).isEqualTo(versions.size());
    }

    // --- fakes ---

    static final class FakeClock implements InstantSource {

        private volatile Instant now;

        FakeClock(Instant now) {
            this.now = now;
        }

        void set(Instant now) {
            this.now = now;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    static final class FakeRepository implements RoomRepository {

        final Map<RoomId, Room> byId = new ConcurrentHashMap<>();
        final Map<RoomCode, Room> byCode = new ConcurrentHashMap<>();
        int addAttempts;

        @Override
        public synchronized boolean add(Room room) {
            addAttempts++;
            if (byCode.putIfAbsent(room.code(), room) != null) {
                return false;
            }
            byId.put(room.id(), room);
            return true;
        }

        @Override
        public Optional<Room> findById(RoomId id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public Optional<Room> findByCode(RoomCode code) {
            return Optional.ofNullable(byCode.get(code));
        }

        @Override
        public List<RoomId> ids() {
            return List.copyOf(byId.keySet());
        }
    }

    /** Keeps the one wake-up per room that the port promises; the test fires it by hand. */
    static final class ManualScheduler implements DeadlineScheduler {

        private record Wakeup(Instant at, Runnable task) {}

        private final Map<RoomId, Wakeup> wakeups = new HashMap<>();

        @Override
        public synchronized void schedule(RoomId roomId, Instant at, Runnable task) {
            wakeups.put(roomId, new Wakeup(at, task));
        }

        @Override
        public synchronized void cancel(RoomId roomId) {
            wakeups.remove(roomId);
        }

        synchronized Optional<Instant> deadlineOf(RoomId roomId) {
            return Optional.ofNullable(wakeups.get(roomId)).map(Wakeup::at);
        }

        synchronized Map<RoomId, Wakeup> pending() {
            return Map.copyOf(wakeups);
        }

        void fire(RoomId roomId) {
            Runnable task;
            synchronized (this) {
                task = wakeups.remove(roomId).task();
            }
            task.run();
        }
    }

    /** Records what is published, and fails if anything is published outside the room's lock. */
    static final class CapturingPublisher implements RoomEventPublisher {

        final Map<RoomId, List<RoomEvent>> published = Collections.synchronizedMap(new HashMap<>());
        private final List<RoomEvent> all = Collections.synchronizedList(new ArrayList<>());
        final List<RoomService> services = new CopyOnWriteArrayList<>();

        @Override
        public void publish(RoomId roomId, List<RoomEvent> events) {
            if (services.stream().noneMatch(service -> service.isLockedByCurrentThread(roomId))) {
                throw new AssertionError("events published outside the lock of room " + roomId);
            }
            published.computeIfAbsent(roomId, id -> new ArrayList<>()).addAll(events);
            all.addAll(events);
        }

        List<RoomEvent> events() {
            synchronized (all) {
                return List.copyOf(all);
            }
        }

        void clear() {
            published.clear();
            all.clear();
        }
    }

    static final class CountingTokens implements TokenIssuer {

        private int next;

        @Override
        public synchronized IssuedToken issue() {
            String token = "pbt_test" + next++;
            return new IssuedToken(token, TokenHash.of(token));
        }
    }
}
