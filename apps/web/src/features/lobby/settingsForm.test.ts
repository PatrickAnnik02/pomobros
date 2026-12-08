import { describe, expect, it } from 'vitest';
import { DEFAULT_SETTINGS, planningOptionOf, toSettingsInput } from './settingsForm.ts';

describe('toSettingsInput', () => {
  it('defaults_areTheServerDefaults', () => {
    expect(toSettingsInput(DEFAULT_SETTINGS)).toEqual({
      planningMs: 60_000,
      focusMs: 1_500_000,
      shortBreakMs: 300_000,
      longBreakMs: 900_000,
      longBreakEvery: 4,
      targetCycles: null,
      strict: false,
      externalLink: null,
    });
  });

  it('minutes_becomeWholeMilliseconds', () => {
    // A fraction of a minute, as development allows: 0.1 min is 6 s.
    expect(toSettingsInput({ ...DEFAULT_SETTINGS, focusMinutes: '0.1' }).focusMs).toBe(6_000);
    expect(toSettingsInput({ ...DEFAULT_SETTINGS, focusMinutes: '0.0166667' }).focusMs).toBe(1_000);
  });

  it('targetAndLink_areSentWhenGiven', () => {
    const input = toSettingsInput({
      ...DEFAULT_SETTINGS,
      targetCycles: '6',
      strict: true,
      externalLink: '  https://discord.gg/abc123 ',
    });

    expect(input).toMatchObject({
      targetCycles: 6,
      strict: true,
      externalLink: 'https://discord.gg/abc123',
    });
  });

  it('planningOption_acceptsOnlyTheAllowedWindows', () => {
    expect(planningOptionOf('90000')).toBe(90_000);
    expect(planningOptionOf('0')).toBe(0);
    expect(planningOptionOf('45000')).toBe(DEFAULT_SETTINGS.planningMs);
  });
});
