import commonSchema from '@pomobros/protocol/schemas/common.schema.json';
import type { ErrorCode } from '@pomobros/protocol';

// The protocol's ErrorCode enum, read from its JSON Schema so the list has a single source (ADR 0012).
const ERROR_CODES: ReadonlySet<string> = new Set(commonSchema.$defs.ErrorCode.enum);

/** Whether a string from the wire (a STOMP ERROR header, a Problem body) is a known error code. */
export function isErrorCode(value: unknown): value is ErrorCode {
  return typeof value === 'string' && ERROR_CODES.has(value);
}
