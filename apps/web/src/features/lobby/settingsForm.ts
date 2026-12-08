import type { PlanningMs, SettingsInput } from '@pomobros/protocol';

// The settings form keeps what the inputs show (minutes as text) and turns it into the request.
// The server validates every rule (SPEC §3.2); the inputs only guide with min and max.

export const PLANNING_OPTIONS: readonly PlanningMs[] = [0, 30_000, 60_000, 90_000];

export interface SettingsFormValues {
  planningMs: PlanningMs;
  focusMinutes: string;
  shortBreakMinutes: string;
  longBreakMinutes: string;
  longBreakEvery: string;
  targetCycles: string;
  strict: boolean;
  externalLink: string;
}

/** The server's defaults: 60 s / 25 min / 5 min / 15 min / every 4 / no target / not strict / no link. */
export const DEFAULT_SETTINGS: SettingsFormValues = {
  planningMs: 60_000,
  focusMinutes: '25',
  shortBreakMinutes: '5',
  longBreakMinutes: '15',
  longBreakEvery: '4',
  targetCycles: '',
  strict: false,
  externalLink: '',
};

/** Limits in minutes, as SPEC §3.2 sets them. */
export const DURATION_LIMITS = {
  focus: { min: 5, max: 90 },
  shortBreak: { min: 1, max: 30 },
  longBreak: { min: 5, max: 60 },
} as const;

export const LONG_BREAK_EVERY_LIMITS = { min: 2, max: 8 } as const;
export const TARGET_CYCLES_LIMITS = { min: 1, max: 24 } as const;

/** Request paths of the fields, as a VALIDATION_FAILED names them in errors[].field (SPEC §4.2). */
export const FIELDS = {
  nickname: 'nickname',
  planningMs: 'settings.planningMs',
  focusMs: 'settings.focusMs',
  shortBreakMs: 'settings.shortBreakMs',
  longBreakMs: 'settings.longBreakMs',
  longBreakEvery: 'settings.longBreakEvery',
  targetCycles: 'settings.targetCycles',
  externalLink: 'settings.externalLink',
} as const;

const MINUTE_MS = 60_000;

const minutesToMs = (minutes: string) => Math.round(Number(minutes) * MINUTE_MS);

export function planningOptionOf(value: string): PlanningMs {
  return PLANNING_OPTIONS.find((option) => String(option) === value) ?? DEFAULT_SETTINGS.planningMs;
}

export function toSettingsInput(values: SettingsFormValues): SettingsInput {
  const link = values.externalLink.trim();
  const target = values.targetCycles.trim();
  return {
    planningMs: values.planningMs,
    focusMs: minutesToMs(values.focusMinutes),
    shortBreakMs: minutesToMs(values.shortBreakMinutes),
    longBreakMs: minutesToMs(values.longBreakMinutes),
    longBreakEvery: Number(values.longBreakEvery),
    targetCycles: target === '' ? null : Number(target),
    strict: values.strict,
    externalLink: link === '' ? null : link,
  };
}
