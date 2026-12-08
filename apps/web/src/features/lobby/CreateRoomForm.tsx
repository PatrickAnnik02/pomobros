import type { ErrorCode } from '@pomobros/protocol';
import { useId, useState, type SubmitEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router';
import {
  fieldErrorsOf,
  toRequestFailure,
  type RequestFailure,
} from '../../shared/api/formError.ts';
import { createRoom } from '../../shared/api/http.ts';
import { saveCredentials } from '../../realtime/credentials.ts';
import { Field } from '../../shared/ui/Field.tsx';
import { FailureText } from '../../shared/ui/FailureText.tsx';
import ui from '../../shared/ui/ui.module.css';
import {
  DEFAULT_SETTINGS,
  DURATION_LIMITS,
  FIELDS,
  LONG_BREAK_EVERY_LIMITS,
  PLANNING_OPTIONS,
  planningOptionOf,
  TARGET_CYCLES_LIMITS,
  toSettingsInput,
  type SettingsFormValues,
} from './settingsForm.ts';

// In development and in the E2E build (`vite build --mode e2e`) the server accepts durations down to
// 1 s (SPEC §3.2), so the inputs take fractions of a minute: a whole cycle can be tried in seconds.
const SHORT_DURATIONS = import.meta.env.DEV || import.meta.env.MODE === 'e2e';
const ONE_SECOND_IN_MINUTES = 1 / 60;

function durationInputLimits(limits: { min: number; max: number }) {
  return SHORT_DURATIONS
    ? { min: ONE_SECOND_IN_MINUTES, max: limits.max, step: 'any' }
    : { min: limits.min, max: limits.max, step: 1 };
}

/** Creates a room and enters it as host. */
export function CreateRoomForm() {
  const { t } = useTranslation(['lobby', 'errors']);
  const navigate = useNavigate();
  const id = useId();
  const [nickname, setNickname] = useState('');
  const [values, setValues] = useState<SettingsFormValues>(DEFAULT_SETTINGS);
  const [submitting, setSubmitting] = useState(false);
  const [failure, setFailure] = useState<RequestFailure | null>(null);
  const [fieldErrors, setFieldErrors] = useState<ReadonlyMap<string, ErrorCode>>(new Map());

  const set = <K extends keyof SettingsFormValues>(key: K, value: SettingsFormValues[K]) => {
    setValues((current) => ({ ...current, [key]: value }));
  };
  const errorOf = (path: string) => {
    const code = fieldErrors.get(path);
    return code === undefined ? undefined : t(`errors:${code}`);
  };

  const submit = async (event: SubmitEvent<HTMLFormElement>) => {
    event.preventDefault();
    setSubmitting(true);
    setFailure(null);
    setFieldErrors(new Map());
    try {
      const access = await createRoom({ nickname, settings: toSettingsInput(values) });
      saveCredentials(access.roomId, access.participant);
      void navigate(`/r/${access.code}`);
    } catch (error) {
      setFailure(toRequestFailure(error));
      setFieldErrors(fieldErrorsOf(error));
      setSubmitting(false);
    }
  };

  const minutesHint = (limits: { min: number; max: number }) =>
    SHORT_DURATIONS
      ? t('create.minutesHintDev', { max: limits.max })
      : t('create.minutesHint', { min: limits.min, max: limits.max });

  return (
    <section className={ui.card} aria-labelledby={`${id}-title`}>
      <h2 id={`${id}-title`} className={ui.cardTitle}>
        {t('create.title')}
      </h2>
      <form className={ui.form} onSubmit={(event) => void submit(event)}>
        {failure !== null && (
          <p role="alert" className={ui.alert}>
            <FailureText failure={failure} />
          </p>
        )}
        <Field id={`${id}-nickname`} label={t('nickname')} error={errorOf(FIELDS.nickname)}>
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

        <Field
          id={`${id}-planning`}
          label={t('create.planning')}
          hint={t('create.planningHint')}
          error={errorOf(FIELDS.planningMs)}
        >
          {(control) => (
            <select
              {...control}
              className={ui.input}
              value={String(values.planningMs)}
              onChange={(event) => {
                set('planningMs', planningOptionOf(event.target.value));
              }}
            >
              {PLANNING_OPTIONS.map((option) => (
                <option key={option} value={String(option)}>
                  {option === 0
                    ? t('create.planningNone')
                    : t('create.planningSeconds', { count: option / 1000 })}
                </option>
              ))}
            </select>
          )}
        </Field>

        <Field
          id={`${id}-focus`}
          label={t('create.focus')}
          hint={minutesHint(DURATION_LIMITS.focus)}
          error={errorOf(FIELDS.focusMs)}
        >
          {(control) => (
            <input
              {...control}
              {...durationInputLimits(DURATION_LIMITS.focus)}
              className={ui.input}
              type="number"
              inputMode="decimal"
              required
              value={values.focusMinutes}
              onChange={(event) => {
                set('focusMinutes', event.target.value);
              }}
            />
          )}
        </Field>

        <Field
          id={`${id}-short-break`}
          label={t('create.shortBreak')}
          hint={minutesHint(DURATION_LIMITS.shortBreak)}
          error={errorOf(FIELDS.shortBreakMs)}
        >
          {(control) => (
            <input
              {...control}
              {...durationInputLimits(DURATION_LIMITS.shortBreak)}
              className={ui.input}
              type="number"
              inputMode="decimal"
              required
              value={values.shortBreakMinutes}
              onChange={(event) => {
                set('shortBreakMinutes', event.target.value);
              }}
            />
          )}
        </Field>

        <Field
          id={`${id}-long-break`}
          label={t('create.longBreak')}
          hint={minutesHint(DURATION_LIMITS.longBreak)}
          error={errorOf(FIELDS.longBreakMs)}
        >
          {(control) => (
            <input
              {...control}
              {...durationInputLimits(DURATION_LIMITS.longBreak)}
              className={ui.input}
              type="number"
              inputMode="decimal"
              required
              value={values.longBreakMinutes}
              onChange={(event) => {
                set('longBreakMinutes', event.target.value);
              }}
            />
          )}
        </Field>

        <Field
          id={`${id}-long-break-every`}
          label={t('create.longBreakEvery')}
          hint={t('create.longBreakEveryHint', LONG_BREAK_EVERY_LIMITS)}
          error={errorOf(FIELDS.longBreakEvery)}
        >
          {(control) => (
            <input
              {...control}
              {...LONG_BREAK_EVERY_LIMITS}
              className={ui.input}
              type="number"
              inputMode="numeric"
              step={1}
              required
              value={values.longBreakEvery}
              onChange={(event) => {
                set('longBreakEvery', event.target.value);
              }}
            />
          )}
        </Field>

        <Field
          id={`${id}-target-cycles`}
          label={t('create.targetCycles')}
          hint={t('create.targetCyclesHint', TARGET_CYCLES_LIMITS)}
          error={errorOf(FIELDS.targetCycles)}
        >
          {(control) => (
            <input
              {...control}
              {...TARGET_CYCLES_LIMITS}
              className={ui.input}
              type="number"
              inputMode="numeric"
              step={1}
              value={values.targetCycles}
              onChange={(event) => {
                set('targetCycles', event.target.value);
              }}
            />
          )}
        </Field>

        <div className={ui.field}>
          <label className={ui.checkbox}>
            <input
              type="checkbox"
              checked={values.strict}
              aria-describedby={`${id}-strict-hint`}
              onChange={(event) => {
                set('strict', event.target.checked);
              }}
            />
            {t('create.strict')}
          </label>
          <p id={`${id}-strict-hint`} className={ui.hint}>
            {t('create.strictHint')}
          </p>
        </div>

        <Field
          id={`${id}-link`}
          label={t('create.externalLink')}
          hint={t('create.externalLinkHint')}
          error={errorOf(FIELDS.externalLink)}
        >
          {(control) => (
            <input
              {...control}
              className={ui.input}
              type="url"
              inputMode="url"
              placeholder={t('create.externalLinkPlaceholder')}
              value={values.externalLink}
              onChange={(event) => {
                set('externalLink', event.target.value);
              }}
            />
          )}
        </Field>

        <div className={ui.actions}>
          <button className={ui.button} type="submit" disabled={submitting}>
            {submitting ? t('create.submitting') : t('create.submit')}
          </button>
        </div>
      </form>
    </section>
  );
}
