package dev.pomobros.room.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.pomobros.room.domain.event.ParticipantJoined;
import dev.pomobros.room.domain.event.PhaseChanged;
import dev.pomobros.room.domain.event.RoomEvent;
import dev.pomobros.room.domain.event.TimerPaused;
import dev.pomobros.room.domain.mode.SynchronousMode;
import dev.pomobros.room.domain.mode.TimerCommand;
import dev.pomobros.room.domain.timer.Phase;
import dev.pomobros.room.domain.timer.TimerState;
import dev.pomobros.room.domain.timer.TransitionCause;
import dev.pomobros.shared.error.DomainException;
import dev.pomobros.shared.error.ErrorCode;
import dev.pomobros.shared.id.ParticipantId;
import dev.pomobros.shared.id.RoomId;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.stream.IntStream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** Room aggregate of phase 1 (SPEC §3.2, §3.4): participants, capacity, host, versions and delegation to the mode. */
class RoomTest {

    private static final Instant T0 = Instant.parse("2026-12-05T10:00:00Z");
    private static final RoomId ROOM_ID = new RoomId(UUID.fromString("8f0c2b1e-5d7a-4c1e-9b0a-2f6d3e1c4a77"));
    private static final RoomCode CODE = RoomCode.parse("K7M2QX");

    private static int nextId;

    private static NewParticipant newcomer(String nickname) {
        nextId++;
        UUID uuid = new UUID(0x0000_0000_0000_4000L | ((long) nextId << 16), 0x8000_0000_0000_0000L | nextId);
        return new NewParticipant(new ParticipantId(uuid), Nickname.of(nickname), TokenHash.of("pbt_" + nextId));
    }

    private static Room room(RoomRules rules, RoomSettings settings, NewParticipant host) {
        return Room.create(ROOM_ID, CODE, rules, settings, SynchronousMode::new, host, T0);
    }

    private static Room room(NewParticipant host) {
        return room(RoomRules.defaults(), RoomSettings.defaults(), host);
    }

    private static TimerState timerState(Room room) {
        return ((SynchronousMode) room.mode()).timer().state();
    }

    private static void assertRejected(ThrowingCallable call, ErrorCode code) {
        assertThatThrownBy(call)
                .isInstanceOfSatisfying(
                        DomainException.class, e -> assertThat(e.code()).isEqualTo(code));
    }

    @Nested
    class Creation {

        @Test
        void creator_isTheHostAndOnlyParticipant_atVersionZero() {
            NewParticipant ana = newcomer("Ana");
            Instant withNanos = T0.plusNanos(1_234_567);

            Room room = Room.create(
                    ROOM_ID, CODE, RoomRules.defaults(), RoomSettings.defaults(), SynchronousMode::new, ana, withNanos);

            assertThat(room.id()).isEqualTo(ROOM_ID);
            assertThat(room.code()).isEqualTo(CODE);
            assertThat(room.version()).isZero();
            assertThat(room.hostId()).isEqualTo(ana.id());
            assertThat(room.roleOf(ana.id())).isEqualTo(Role.HOST);
            assertThat(room.createdAt()).isEqualTo(T0.plusMillis(1));
            assertThat(room.participants())
                    .containsExactly(new Participant(ana.id(), ana.nickname(), ana.tokenHash(), T0.plusMillis(1)));
        }

        @Test
        void mode_isBuiltFromTheSettings() {
            RoomSettings settings = new RoomSettings(
                    Duration.ZERO,
                    Duration.ofMinutes(50),
                    Duration.ofMinutes(10),
                    Duration.ofMinutes(30),
                    2,
                    OptionalInt.of(3),
                    true,
                    Optional.empty());

            Room room = room(RoomRules.defaults(), settings, newcomer("Ana"));

            assertThat(room.settings()).isEqualTo(settings);
            assertThat(room.mode()).isInstanceOf(SynchronousMode.class);
            assertThat(timerState(room)).isEqualTo(TimerState.IDLE);
            assertThat(room.nextDeadline()).isEmpty();
        }
    }

    @Nested
    class Joining {

        @Test
        void newcomer_joinsAsMember_andTheEventCarriesVersionOne() {
            Room room = room(newcomer("Ana"));
            NewParticipant tomi = newcomer("Tomi");

            List<RoomEvent> events = room.join(tomi, T0.plusSeconds(30));

            assertThat(events)
                    .containsExactly(new RoomEvent(
                            1, new ParticipantJoined(tomi.id(), tomi.nickname(), Role.MEMBER, T0.plusSeconds(30))));
            assertThat(room.version()).isEqualTo(1);
            assertThat(room.roleOf(tomi.id())).isEqualTo(Role.MEMBER);
            assertThat(room.participants())
                    .extracting(Participant::nickname)
                    .extracting(Nickname::value)
                    .containsExactly("Ana", "Tomi");
        }

        @Test
        void nickname_isUniqueIgnoringCase() {
            Room room = room(newcomer("Ana"));

            assertRejected(() -> room.join(newcomer("ANA"), T0), ErrorCode.NICKNAME_TAKEN);
            assertRejected(() -> room.join(newcomer("  ana "), T0), ErrorCode.NICKNAME_TAKEN);
        }

        @Test
        void nickname_isComparedAfterUnicodeNormalization() {
            String composed = "Jos" + Character.toString(0x00E9); // é as one code point
            String decomposed = "Jos" + "e" + Character.toString(0x0301); // e + combining acute accent
            Room room = room(newcomer(composed));

            assertRejected(() -> room.join(newcomer(decomposed), T0), ErrorCode.NICKNAME_TAKEN);
        }

        @Test
        void takenNickname_isReportedWithItsField() {
            Room room = room(newcomer("Ana"));

            assertThatThrownBy(() -> room.join(newcomer("Ana"), T0))
                    .isInstanceOfSatisfying(
                            DomainException.class, e -> assertThat(e.field()).hasValue("nickname"));
        }

        @Test
        void capacity_admitsSixteenParticipants_andRejectsTheSeventeenth() {
            Room room = room(newcomer("P1"));
            IntStream.rangeClosed(2, 16).forEach(i -> room.join(newcomer("P" + i), T0));

            assertThat(room.participants()).hasSize(RoomRules.DEFAULT_CAPACITY);
            assertRejected(() -> room.join(newcomer("P17"), T0), ErrorCode.ROOM_FULL);
            assertThat(room.participants()).hasSize(16);
            assertThat(room.version()).isEqualTo(15);
        }

        @Test
        void fullRoom_reportsRoomFull_evenIfTheNicknameIsAlsoTaken() {
            Room room = room(new RoomRules(2), RoomSettings.defaults(), newcomer("Ana"));
            room.join(newcomer("Tomi"), T0);

            assertRejected(() -> room.join(newcomer("Ana"), T0), ErrorCode.ROOM_FULL);
        }

        @Test
        void capacity_comesFromTheRules() {
            Room room = room(new RoomRules(1), RoomSettings.defaults(), newcomer("Ana"));

            assertRejected(() -> room.join(newcomer("Tomi"), T0), ErrorCode.ROOM_FULL);
        }

        @Test
        void rejectedJoin_changesNothing() {
            Room room = room(newcomer("Ana"));
            NewParticipant duplicate = newcomer("ana");

            assertRejected(() -> room.join(duplicate, T0), ErrorCode.NICKNAME_TAKEN);

            assertThat(room.version()).isZero();
            assertThat(room.participants()).hasSize(1);
            assertThat(room.participant(duplicate.id())).isEmpty();
            assertThat(room.participantByToken(duplicate.tokenHash())).isEmpty();
        }

        @Test
        void identityThatAlreadyExists_isAProgrammingError() {
            NewParticipant ana = newcomer("Ana");
            Room room = room(ana);
            NewParticipant other = newcomer("Tomi");

            assertThatIllegalArgumentException()
                    .isThrownBy(() -> room.join(new NewParticipant(ana.id(), Nickname.of("X"), other.tokenHash()), T0));
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> room.join(new NewParticipant(other.id(), Nickname.of("X"), ana.tokenHash()), T0));
        }

        @Test
        void participant_isFoundByTheHashOfTheirToken() {
            Room room = room(newcomer("Ana"));
            NewParticipant tomi = newcomer("Tomi");
            String tomisToken = "pbt_" + nextId;
            room.join(tomi, T0);

            assertThat(room.participantByToken(TokenHash.of(tomisToken)))
                    .map(Participant::id)
                    .hasValue(tomi.id());
            assertThat(room.participantByToken(TokenHash.of("pbt_unknown"))).isEmpty();
        }
    }

    @Nested
    class Commands {

        @Test
        void host_controlsTheTimer() {
            NewParticipant ana = newcomer("Ana");
            Room room = room(ana);

            List<RoomEvent> events = room.handle(new TimerCommand.Start(), ana.id(), T0);

            assertThat(events).singleElement().satisfies(e -> {
                assertThat(e.version()).isEqualTo(1);
                assertThat(e.event())
                        .isInstanceOfSatisfying(
                                PhaseChanged.class,
                                changed -> assertThat(changed.cause()).isEqualTo(TransitionCause.START));
            });
            assertThat(timerState(room)).isInstanceOf(TimerState.Running.class);
            assertThat(room.nextDeadline()).hasValue(T0.plusSeconds(60));
        }

        @Test
        void member_cannotControlTheTimer() {
            Room room = room(newcomer("Ana"));
            NewParticipant tomi = newcomer("Tomi");
            room.join(tomi, T0);

            assertRejected(() -> room.handle(new TimerCommand.Start(), tomi.id(), T0), ErrorCode.NOT_HOST);
            assertThat(room.version()).isEqualTo(1);
            assertThat(timerState(room)).isEqualTo(TimerState.IDLE);
        }

        @Test
        void notHost_isCheckedBeforeTheTimerRules() {
            Room room = room(newcomer("Ana"));
            NewParticipant tomi = newcomer("Tomi");
            room.join(tomi, T0);

            // resume in Idle is INVALID_TRANSITION for the host, but a member hears NOT_HOST.
            assertRejected(() -> room.handle(new TimerCommand.Resume(), tomi.id(), T0), ErrorCode.NOT_HOST);
        }

        @Test
        void rejectedCommand_changesNothing() {
            NewParticipant ana = newcomer("Ana");
            Room room = room(ana);

            assertRejected(() -> room.handle(new TimerCommand.Pause(), ana.id(), T0), ErrorCode.INVALID_TRANSITION);
            assertThat(room.version()).isZero();
        }

        @Test
        void unknownActor_isAProgrammingError() {
            Room room = room(newcomer("Ana"));

            assertThatIllegalArgumentException()
                    .isThrownBy(() -> room.handle(
                            new TimerCommand.Start(), newcomer("Nobody").id(), T0));
        }

        @Test
        void strictRoom_rejectsPauseDuringFocus() {
            NewParticipant ana = newcomer("Ana");
            RoomSettings strict = new RoomSettings(
                    Duration.ZERO,
                    Duration.ofMinutes(25),
                    Duration.ofMinutes(5),
                    Duration.ofMinutes(15),
                    4,
                    OptionalInt.empty(),
                    true,
                    Optional.empty());
            Room room = room(RoomRules.defaults(), strict, ana);
            room.handle(new TimerCommand.Start(), ana.id(), T0);

            assertRejected(
                    () -> room.handle(new TimerCommand.Pause(), ana.id(), T0.plusSeconds(1)),
                    ErrorCode.NOT_ALLOWED_IN_STRICT_FOCUS);
        }
    }

    @Nested
    class CatchUpAndVersions {

        @Test
        void everyEvent_incrementsTheVersionByOne_acrossJoinsCommandsAndDeadlines() {
            NewParticipant ana = newcomer("Ana");
            Room room = room(ana);

            long v1 = room.join(newcomer("Tomi"), T0).getLast().version();
            long v2 = room.handle(new TimerCommand.Start(), ana.id(), T0)
                    .getLast()
                    .version();
            long v3 = room.advanceIfDue(T0.plusSeconds(60)).getLast().version();
            long v4 = room.handle(new TimerCommand.Pause(), ana.id(), T0.plusSeconds(61))
                    .getLast()
                    .version();

            assertThat(List.of(v1, v2, v3, v4)).containsExactly(1L, 2L, 3L, 4L);
            assertThat(room.version()).isEqualTo(4);
        }

        @Test
        void advanceIfDue_withNothingDue_emitsNothing() {
            NewParticipant ana = newcomer("Ana");
            Room room = room(ana);
            room.handle(new TimerCommand.Start(), ana.id(), T0);

            assertThat(room.advanceIfDue(T0.plusSeconds(59))).isEmpty();
            assertThat(room.version()).isEqualTo(1);
        }

        @Test
        void dueDeadline_mustBeAppliedBeforeAnyChange() {
            NewParticipant ana = newcomer("Ana");
            Room room = room(ana);
            room.handle(new TimerCommand.Start(), ana.id(), T0);
            Instant due = T0.plusSeconds(60);

            assertThatIllegalStateException().isThrownBy(() -> room.handle(new TimerCommand.Pause(), ana.id(), due));
            assertThatIllegalStateException().isThrownBy(() -> room.join(newcomer("Tomi"), due));
            assertThat(room.version()).isEqualTo(1);
        }

        @Test
        void catchUpEvents_survive_whenTheCommandThatFollowsIsRejected() {
            NewParticipant ana = newcomer("Ana");
            Room room = room(ana);
            room.handle(new TimerCommand.Start(), ana.id(), T0);
            Instant due = T0.plusSeconds(60);

            List<RoomEvent> catchUp = room.advanceIfDue(due);
            assertRejected(() -> room.handle(new TimerCommand.Resume(), ana.id(), due), ErrorCode.INVALID_TRANSITION);

            assertThat(catchUp)
                    .singleElement()
                    .satisfies(e -> assertThat(e.version()).isEqualTo(2));
            assertThat(room.version()).isEqualTo(2);
            assertThat(((TimerState.Running) timerState(room)).phase()).isEqualTo(Phase.FOCUS);
        }

        @Test
        void pausedTimer_hasNoDeadline() {
            NewParticipant ana = newcomer("Ana");
            Room room = room(ana);
            room.handle(new TimerCommand.Start(), ana.id(), T0);

            List<RoomEvent> events = room.handle(new TimerCommand.Pause(), ana.id(), T0.plusSeconds(10));

            assertThat(events).singleElement().extracting(RoomEvent::event).isInstanceOf(TimerPaused.class);
            assertThat(room.nextDeadline()).isEmpty();
        }
    }

    @Test
    void rules_rejectANonPositiveCapacity() {
        assertThatIllegalArgumentException().isThrownBy(() -> new RoomRules(0));
        assertThat(RoomRules.defaults().capacity()).isEqualTo(16);
    }
}
