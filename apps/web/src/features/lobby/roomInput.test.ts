import { describe, expect, it } from 'vitest';
import { roomCodeFrom } from './roomInput.ts';

describe('roomCodeFrom', () => {
  it.each([
    ['K7M2QX', 'K7M2QX'],
    ['  k7m2qx ', 'k7m2qx'],
    ['https://pomobros.app/r/K7M2QX', 'K7M2QX'],
    ['http://localhost:5173/r/k7m2qx?from=chat#top', 'k7m2qx'],
    ['pomobros.app/r/K7M2QX/', 'K7M2QX'],
  ])('%j → %j', (input, code) => {
    expect(roomCodeFrom(input)).toBe(code);
  });
});
