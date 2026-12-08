import type { ErrorCode, ParticipantCredentials, RoomPreview } from '@pomobros/protocol';
import { useCallback, useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate, useParams } from 'react-router';
import { clearCredentials, loadCredentials, saveCredentials } from '../../realtime/credentials.ts';
import { toRequestFailure, type RequestFailure } from '../../shared/api/formError.ts';
import { previewRoom } from '../../shared/api/http.ts';
import { FailureText } from '../../shared/ui/FailureText.tsx';
import { NotFound } from '../../shared/ui/NotFound.tsx';
import ui from '../../shared/ui/ui.module.css';
import { JoinRoomForm } from '../lobby/JoinRoomForm.tsx';
import { RoomView } from './RoomView.tsx';

type PageState =
  | { kind: 'loading' }
  | { kind: 'notFound' }
  | { kind: 'failed'; failure: RequestFailure }
  | {
      kind: 'ready';
      preview: RoomPreview;
      credentials: ParticipantCredentials | null;
      notice: ErrorCode | null;
    };

/** /r/{code}: the room if this tab already has an identity in it, or its preview and the join form. */
export function RoomPage() {
  const { code = '' } = useParams();
  // A new code is a new page: the state starts over.
  return <RoomRoute key={code} code={code} />;
}

function RoomRoute({ code }: { code: string }) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const [state, setState] = useState<PageState>({ kind: 'loading' });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    let cancelled = false;
    previewRoom(code).then(
      (preview) => {
        if (cancelled) return;
        if (preview.code !== code) {
          // The link shows the canonical code (the server accepts it spelled loosely).
          void navigate(`/r/${preview.code}`, { replace: true });
          return;
        }
        setState({
          kind: 'ready',
          preview,
          credentials: loadCredentials(preview.roomId),
          notice: null,
        });
      },
      (error: unknown) => {
        if (cancelled) return;
        const failure = toRequestFailure(error);
        setState(
          failure.kind === 'code' && failure.code === 'ROOM_NOT_FOUND'
            ? { kind: 'notFound' }
            : { kind: 'failed', failure },
        );
      },
    );
    return () => {
      cancelled = true;
    };
  }, [code, navigate, attempt]);

  const roomId = state.kind === 'ready' ? state.preview.roomId : null;
  const onCredentialsRejected = useCallback(
    (rejectedCode: ErrorCode) => {
      if (roomId === null) return;
      clearCredentials(roomId);
      setState((current) => {
        if (rejectedCode === 'ROOM_NOT_FOUND') return { kind: 'notFound' };
        return current.kind === 'ready'
          ? { ...current, credentials: null, notice: rejectedCode }
          : current;
      });
    },
    [roomId],
  );

  switch (state.kind) {
    case 'loading':
      return (
        <main className={ui.page}>
          <p role="status">{t('loading')}</p>
        </main>
      );
    case 'notFound':
      return <NotFound message={t('roomNotFound')} />;
    case 'failed':
      return (
        <main className={ui.page}>
          <div className={ui.card}>
            <p role="alert" className={ui.alert}>
              <FailureText failure={state.failure} />
            </p>
            <div className={ui.actions}>
              <button
                className={ui.button}
                type="button"
                onClick={() => {
                  setState({ kind: 'loading' });
                  setAttempt((n) => n + 1);
                }}
              >
                {t('retry')}
              </button>
            </div>
          </div>
        </main>
      );
    case 'ready':
      if (state.credentials !== null) {
        return (
          <RoomView
            roomId={state.preview.roomId}
            token={state.credentials.reconnectToken}
            onCredentialsRejected={onCredentialsRejected}
          />
        );
      }
      return (
        <main className={ui.page}>
          <JoinRoomForm
            preview={state.preview}
            notice={state.notice}
            onJoined={(access) => {
              saveCredentials(access.roomId, access.participant);
              setState({ ...state, credentials: access.participant, notice: null });
            }}
          />
        </main>
      );
  }
}
