import type { ErrorCode, RoomAccess, RoomPreview } from '@pomobros/protocol';
import { useId, useState, type SubmitEvent } from 'react';
import { useTranslation } from 'react-i18next';
import {
  fieldErrorsOf,
  toRequestFailure,
  type RequestFailure,
} from '../../shared/api/formError.ts';
import { joinRoom } from '../../shared/api/http.ts';
import { Field } from '../../shared/ui/Field.tsx';
import { FailureText } from '../../shared/ui/FailureText.tsx';
import ui from '../../shared/ui/ui.module.css';
import { usePhaseLabel } from '../../shared/ui/usePhaseLabel.ts';
import styles from './JoinRoomForm.module.css';

interface JoinRoomFormProps {
  preview: RoomPreview;
  /** Why the previous identity no longer works (for example INVALID_TOKEN), if that is why we are here. */
  notice?: ErrorCode | null;
  onJoined: (access: RoomAccess) => void;
}

/** The preview of a room and the nickname to join it with (SPEC §4.2). */
export function JoinRoomForm({ preview, notice = null, onJoined }: JoinRoomFormProps) {
  const { t } = useTranslation(['lobby', 'errors']);
  const id = useId();
  const phaseLabel = usePhaseLabel();
  const [nickname, setNickname] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [failure, setFailure] = useState<RequestFailure | null>(null);
  const [nicknameError, setNicknameError] = useState<ErrorCode | null>(null);

  const submit = async (event: SubmitEvent<HTMLFormElement>) => {
    event.preventDefault();
    setSubmitting(true);
    setFailure(null);
    setNicknameError(null);
    try {
      onJoined(await joinRoom(preview.code, { nickname }));
    } catch (error) {
      const requestFailure = toRequestFailure(error);
      const fieldCode = fieldErrorsOf(error).get('nickname');
      if (fieldCode !== undefined) {
        setNicknameError(fieldCode);
      } else if (requestFailure.kind === 'code' && requestFailure.code === 'NICKNAME_TAKEN') {
        setNicknameError('NICKNAME_TAKEN');
      } else {
        setFailure(requestFailure);
      }
      setSubmitting(false);
    }
  };

  return (
    <section className={ui.card} aria-labelledby={`${id}-title`}>
      <h1 id={`${id}-title`} className={ui.cardTitle}>
        {t('join.title', { code: preview.code })}
      </h1>
      <ul className={styles.facts}>
        <li>
          {t('join.participants', { count: preview.participantCount, capacity: preview.capacity })}
        </li>
        <li>{preview.phase === null ? t('join.idle') : phaseLabel(preview.phase)}</li>
        {preview.strict && <li>{t('join.strict')}</li>}
        {preview.goalsEnabled && <li>{t('join.goals')}</li>}
      </ul>
      {notice !== null && (
        <p role="status" className={ui.alert}>
          {t(`errors:${notice}`)} {t('join.joinAgain')}
        </p>
      )}
      <form className={ui.form} onSubmit={(event) => void submit(event)}>
        {failure !== null && (
          <p role="alert" className={ui.alert}>
            <FailureText failure={failure} />
          </p>
        )}
        <Field
          id={`${id}-nickname`}
          label={t('nickname')}

          error={nicknameError === null ? undefined : t(`errors:${nicknameError}`)}
        >
          {(control) => (
            <input
              {...control}
              className={ui.input}
              name="nickname"
              autoComplete="nickname"
              required
              maxLength={24}
              value={nickname}
              onChange={(event) => {
                setNickname(event.target.value);
              }}
            />
          )}
        </Field>
        <div className={ui.actions}>
          <button className={ui.button} type="submit" disabled={submitting}>
            {submitting ? t('join.submitting') : t('join.submit')}
          </button>
        </div>
      </form>
    </section>
  );
}
