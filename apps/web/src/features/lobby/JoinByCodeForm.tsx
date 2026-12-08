import { useId, useState, type SubmitEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router';
import { Field } from '../../shared/ui/Field.tsx';
import ui from '../../shared/ui/ui.module.css';
import { roomCodeFrom } from './roomInput.ts';

/** Goes to a room by its code or its link; the room page shows the preview and asks for a nickname. */
export function JoinByCodeForm() {
  const { t } = useTranslation('lobby');
  const navigate = useNavigate();
  const id = useId();
  const [input, setInput] = useState('');

  const submit = (event: SubmitEvent<HTMLFormElement>) => {
    event.preventDefault();
    const code = roomCodeFrom(input);
    if (code !== '') void navigate(`/r/${encodeURIComponent(code)}`);
  };

  return (
    <section className={ui.card} aria-labelledby={`${id}-title`}>
      <h2 id={`${id}-title`} className={ui.cardTitle}>
        {t('joinByCode.title')}
      </h2>
      <form className={ui.form} onSubmit={submit}>
        <Field id={`${id}-code`} label={t('joinByCode.code')} hint={t('joinByCode.hint')}>
          {(control) => (
            <input
              {...control}
              className={ui.input}
              name="code"
              autoComplete="off"
              autoCapitalize="characters"
              spellCheck={false}
              required
              value={input}
              onChange={(event) => {
                setInput(event.target.value);
              }}
            />
          )}
        </Field>
        <div className={ui.actions}>
          <button className={ui.button} type="submit">
            {t('joinByCode.submit')}
          </button>
        </div>
      </form>
    </section>
  );
}
