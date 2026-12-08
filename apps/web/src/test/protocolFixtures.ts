// The golden examples of packages/protocol, typed: the same fixtures the server tests use (SPEC §7.2).
import type {
  CommandRejectedMessage,
  PhaseChangedMessage,
  ParticipantJoinedMessage,
  RoomSnapshotMessage,
  TimePongMessage,
  TimerFinishedMessage,
  TimerPausedMessage,
  TimerResetMessage,
  TimerResumedMessage,
  TimerStoppedMessage,
} from '@pomobros/protocol';
import commandRejectedJson from '@pomobros/protocol/examples/ws/server-message/command-rejected.json';
import participantJoinedJson from '@pomobros/protocol/examples/ws/server-message/participant-joined.json';
import phaseChangedDeadlineJson from '@pomobros/protocol/examples/ws/server-message/phase-changed-deadline.json';
import phaseChangedSkipJson from '@pomobros/protocol/examples/ws/server-message/phase-changed-skip.json';
import phaseChangedStartJson from '@pomobros/protocol/examples/ws/server-message/phase-changed-start.json';
import roomSnapshotNewRoomJson from '@pomobros/protocol/examples/ws/server-message/room-snapshot-new-room.json';
import roomSnapshotJson from '@pomobros/protocol/examples/ws/server-message/room-snapshot.json';
import timePongJson from '@pomobros/protocol/examples/ws/server-message/time-pong.json';
import timerFinishedJson from '@pomobros/protocol/examples/ws/server-message/timer-finished.json';
import timerPausedJson from '@pomobros/protocol/examples/ws/server-message/timer-paused.json';
import timerResetJson from '@pomobros/protocol/examples/ws/server-message/timer-reset.json';
import timerResumedJson from '@pomobros/protocol/examples/ws/server-message/timer-resumed.json';
import timerStoppedJson from '@pomobros/protocol/examples/ws/server-message/timer-stopped.json';

/** A snapshot at version 57: Ana (host, "you") and Tomi, PLANNING of cycle 4 running, strict, with a link. */
export const roomSnapshot = roomSnapshotJson as RoomSnapshotMessage;
/** A new room at version 0 with an idle timer. */
export const roomSnapshotNewRoom = roomSnapshotNewRoomJson as RoomSnapshotMessage;
export const phaseChangedStart = phaseChangedStartJson as PhaseChangedMessage;
/** Version 58: the PLANNING of the snapshot reached its deadline; FOCUS of cycle 4. */
export const phaseChangedDeadline = phaseChangedDeadlineJson as PhaseChangedMessage;
export const phaseChangedSkip = phaseChangedSkipJson as PhaseChangedMessage;
/** Version 59: Lu joins. */
export const participantJoined = participantJoinedJson as ParticipantJoinedMessage;
export const timerPaused = timerPausedJson as TimerPausedMessage;
export const timerResumed = timerResumedJson as TimerResumedMessage;
export const timerStopped = timerStoppedJson as TimerStoppedMessage;
export const timerFinished = timerFinishedJson as TimerFinishedMessage;
export const timerReset = timerResetJson as TimerResetMessage;
export const commandRejected = commandRejectedJson as CommandRejectedMessage;
export const timePong = timePongJson as TimePongMessage;

export const ROOM_ID = roomSnapshot.roomId;

/** The same message at another version, to build sequences. */
export function atVersion<T extends { version: number }>(message: T, version: number): T {
  return { ...message, version };
}
