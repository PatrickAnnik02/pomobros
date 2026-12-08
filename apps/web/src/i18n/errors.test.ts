import commonSchema from '@pomobros/protocol/schemas/common.schema.json';
import type { ErrorCode } from '@pomobros/protocol';
import { describe, expect, expectTypeOf, it } from 'vitest';
import errors from './locales/es/errors.json';

// SPEC §7.1, "Contrato": every error code of the protocol has its message in the es catalog, and
// the catalog has no message for a code that does not exist.
describe('the errors catalog', () => {
  const codes: string[] = commonSchema.$defs.ErrorCode.enum;

  it('translates every error code of the protocol', () => {
    expect(codes.filter((code) => !(code in errors))).toEqual([]);
  });

  it('has no message for an unknown code', () => {
    expect(Object.keys(errors).filter((key) => !codes.includes(key))).toEqual([]);
  });

  it('covers the ErrorCode type of the generated protocol types', () => {
    // Checked by the typechecker: fails to compile if a code of the type has no message.
    expectTypeOf<Exclude<ErrorCode, keyof typeof errors>>().toEqualTypeOf<never>();
  });

  it('has a non-empty message for each code', () => {
    for (const [code, message] of Object.entries(errors)) {
      expect(message.trim(), code).not.toBe('');
    }
  });
});
