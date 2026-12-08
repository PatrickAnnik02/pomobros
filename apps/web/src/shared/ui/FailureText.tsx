import { useTranslation } from 'react-i18next';
import type { RequestFailure } from '../api/formError.ts';

/** The translated message of a failed request (ADR 0016: the UI translates the server's code). */
export function FailureText({ failure }: { failure: RequestFailure }) {
  const { t } = useTranslation(['common', 'errors']);
  return failure.kind === 'network' ? t('network') : t(`errors:${failure.code}`);
}
