import type { ErrorCode, FieldError } from '@pomobros/protocol';
import { ApiError, NetworkError } from './http.ts';

/** A failed request as the UI shows it: a translated server code, or "could not reach the server". */
export type RequestFailure = { kind: 'code'; code: ErrorCode } | { kind: 'network' };

export function toRequestFailure(error: unknown): RequestFailure {
  if (error instanceof ApiError) return { kind: 'code', code: error.code };
  if (error instanceof NetworkError) return { kind: 'network' };
  console.error(error);
  return { kind: 'code', code: 'INTERNAL_ERROR' };
}

/** The per-field errors of a VALIDATION_FAILED, by request path (settings.focusMs). */
export function fieldErrorsOf(error: unknown): ReadonlyMap<string, ErrorCode> {
  const fields = new Map<string, ErrorCode>();
  if (error instanceof ApiError) {
    for (const { field, code } of error.problem.errors ?? ([] as FieldError[])) {
      if (!fields.has(field)) fields.set(field, code);
    }
  }
  return fields;
}
