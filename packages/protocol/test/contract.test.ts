// Contract tests of the JSON Schemas (SPEC §7.1, "Contrato"): the schemas compile in strict mode,
// every golden example is valid, every message and command has an example, and the schemas reject
// what the contract forbids. The server runs the same examples against the same schemas in Java.
import { existsSync, readdirSync, readFileSync } from 'node:fs';
import { join, relative, sep } from 'node:path';
import { fileURLToPath } from 'node:url';
import Ajv2020 from 'ajv/dist/2020.js';
import { beforeAll, describe, expect, it } from 'vitest';

const packageDir = fileURLToPath(new URL('..', import.meta.url));
const schemasDir = join(packageDir, 'schemas');
const examplesDir = join(packageDir, 'examples');
const BASE_ID = 'https://pomobros.app/protocol/v1/';

type Json = null | boolean | number | string | Json[] | { [key: string]: Json };
type JsonObject = { [key: string]: Json };

function filesUnder(dir: string, suffix: string): string[] {
  return readdirSync(dir, { withFileTypes: true, recursive: true })
    .filter((entry) => entry.isFile() && entry.name.endsWith(suffix))
    .map((entry) => join(entry.parentPath, entry.name))
    .sort();
}

function readJson(path: string): JsonObject {
  return JSON.parse(readFileSync(path, 'utf8')) as JsonObject;
}

function posix(path: string): string {
  return path.split(sep).join('/');
}

const schemaFiles = filesUnder(schemasDir, '.schema.json');
const schemas = new Map(schemaFiles.map((file) => [posix(relative(schemasDir, file)), readJson(file)]));

/**
 * Where an example is validated, by convention: examples/<schema>/<case>.json against
 * schemas/<schema>.schema.json, and examples/<catalog>/<key>/<case>.json against the property
 * <key> of a catalog schema (client-commands).
 */
interface Example {
  file: string;
  schemaPath: string;
  catalogKey: string | null;
  data: JsonObject;
}

function locate(file: string): Example {
  const segments = posix(relative(examplesDir, file)).split('/');
  for (let length = segments.length - 1; length >= 1; length--) {
    const schemaPath = `${segments.slice(0, length).join('/')}.schema.json`;
    if (!schemas.has(schemaPath)) continue;
    const rest = segments.slice(length);
    if (rest.length === 1) return { file, schemaPath, catalogKey: null, data: readJson(file) };
    if (rest.length === 2) return { file, schemaPath, catalogKey: rest[0]!, data: readJson(file) };
  }
  throw new Error(`no schema for example ${relative(packageDir, file)}`);
}

const examples = filesUnder(examplesDir, '.json').map(locate);

let ajv: InstanceType<typeof Ajv2020>;

function schemaRef(schemaPath: string, catalogKey: string | null = null): string {
  return BASE_ID + schemaPath + (catalogKey === null ? '' : `#/properties/${catalogKey}`);
}

function validate(schemaPath: string, data: Json, catalogKey: string | null = null) {
  const validator = ajv.getSchema(schemaRef(schemaPath, catalogKey));
  if (!validator) throw new Error(`schema not found: ${schemaRef(schemaPath, catalogKey)}`);
  const valid = validator(data);
  return { valid, errors: ajv.errorsText(validator.errors) };
}

function exampleData(name: string): JsonObject {
  const example = examples.find((e) => posix(relative(examplesDir, e.file)) === name);
  if (!example) throw new Error(`no example ${name}`);
  return structuredClone(example.data);
}

beforeAll(() => {
  ajv = new Ajv2020({ strict: true, allowUnionTypes: true, allErrors: true });
  for (const schema of schemas.values()) ajv.addSchema(schema);
});

describe('schemas', () => {
  it('compile in strict mode, each with an $id that matches its path', () => {
    for (const [path, schema] of schemas) {
      expect(schema.$id, path).toBe(BASE_ID + path);
      expect(schema.$schema, path).toBe('https://json-schema.org/draft/2020-12/schema');
      expect(() => ajv.getSchema(BASE_ID + path), path).not.toThrow();
    }
  });

  it('give every server message the same envelope', () => {
    const serverMessage = schemas.get('ws/server-message.schema.json')!;
    const defs = serverMessage.$defs as Record<string, JsonObject>;
    const members = (serverMessage.oneOf as JsonObject[]).map((member) => String(member.$ref).replace('#/$defs/', ''));
    expect(members.length).toBeGreaterThan(0);
    for (const name of members) {
      const message = defs[name]!;
      const properties = message.properties as Record<string, JsonObject>;
      expect(message.required, name).toEqual(['type', 'roomId', 'version', 'serverTimeMs', 'payload']);
      expect(message.additionalProperties, name).toBe(false);
      expect(properties.type!.const, name).toMatch(/^[A-Z]+(_[A-Z]+)*$/);
      expect(properties.roomId, name).toEqual({ $ref: '../common.schema.json#/$defs/RoomId' });
      expect(properties.version, name).toEqual({ $ref: '../common.schema.json#/$defs/Version' });
      expect(properties.serverTimeMs, name).toEqual({ $ref: '../common.schema.json#/$defs/EpochMs' });
    }
  });
});

describe('examples', () => {
  it.each(examples.map((e) => [posix(relative(examplesDir, e.file)), e] as const))('%s is valid', (_, example) => {
    const result = validate(example.schemaPath, example.data, example.catalogKey);
    expect(result.errors).toBe('No errors');
    expect(result.valid).toBe(true);
  });

  it('cover every server message type', () => {
    const serverMessage = schemas.get('ws/server-message.schema.json')!;
    const defs = serverMessage.$defs as Record<string, JsonObject>;
    const types = (serverMessage.oneOf as JsonObject[]).map((member) => {
      const message = defs[String(member.$ref).replace('#/$defs/', '')]!;
      return (message.properties as Record<string, JsonObject>).type!.const;
    });
    const covered = new Set(
      examples.filter((e) => e.schemaPath === 'ws/server-message.schema.json').map((e) => e.data.type),
    );
    expect(types.filter((type) => !covered.has(type ?? null))).toEqual([]);
  });

  it('cover every client command', () => {
    const commands = Object.keys(schemas.get('ws/client-commands.schema.json')!.properties as JsonObject);
    const covered = new Set(examples.map((e) => e.catalogKey));
    expect(commands.filter((command) => !covered.has(command))).toEqual([]);
  });

  it('cover every schema that describes a request, a response or a message', () => {
    const roots = [...schemas].filter(([, schema]) => schema.type !== undefined || schema.oneOf !== undefined);
    const covered = new Set(examples.map((e) => e.schemaPath));
    expect(roots.map(([path]) => path).filter((path) => !covered.has(path))).toEqual([]);
  });

  it('are all found (a file outside the convention fails when the suite loads)', () => {
    expect(existsSync(examplesDir)).toBe(true);
    expect(examples.length).toBeGreaterThan(30);
  });
});

describe('the schemas reject', () => {
  const cases: [string, string, (data: JsonObject) => void][] = [
    ['an unknown property', 'ws/server-message/time-pong.json', (d) => ((d.payload as JsonObject).extra = 1)],
    ['an upper-case UUID', 'ws/server-message/time-pong.json', (d) => (d.roomId = String(d.roomId).toUpperCase())],
    ['a UUID that is not version 4', 'rest/room-access/created.json', (d) => (d.roomId = '8f0c2b1e-5d7a-1c1e-9b0a-2f6d3e1c4a77')],
    ['a room code with a U', 'rest/room-preview/idle.json', (d) => (d.code = 'K7M2QU')],
    ['a negative version', 'ws/server-message/time-pong.json', (d) => (d.version = -1)],
    ['an unknown error code', 'ws/server-message/command-rejected.json', (d) => ((d.payload as JsonObject).code = 'OOPS')],
    [
      'a running timer with remainingMs',
      'ws/server-message/phase-changed-deadline.json',
      (d) => (((d.payload as JsonObject).timer as JsonObject).remainingMs = 5),
    ],
    [
      'a paused timer with endsAtMs',
      'ws/server-message/timer-paused.json',
      (d) => (((d.payload as JsonObject).timer as JsonObject).endsAtMs = 1796398200000),
    ],
    [
      'an idle timer with a phase',
      'ws/server-message/timer-stopped.json',
      (d) => (((d.payload as JsonObject).timer as JsonObject).phase = 'FOCUS'),
    ],
    [
      'a phase change whose timer is not running',
      'ws/server-message/phase-changed-start.json',
      (d) => ((d.payload as JsonObject).timer = (exampleData('ws/server-message/timer-paused.json').payload as JsonObject).timer!),
    ],
    [
      'a phase change caused by a pause',
      'ws/server-message/phase-changed-start.json',
      (d) => ((d.payload as JsonObject).cause = 'PAUSE'),
    ],
    [
      'TIMER_FINISHED with an idle timer',
      'ws/server-message/timer-finished.json',
      (d) => ((d.payload as JsonObject).timer = (exampleData('ws/server-message/timer-reset.json').payload as JsonObject).timer!),
    ],
    [
      'a message whose type does not match its payload',
      'ws/server-message/time-pong.json',
      (d) => (d.type = 'TIMER_PAUSED'),
    ],
    [
      'a snapshot without participants',
      'ws/server-message/room-snapshot.json',
      (d) => ((d.payload as JsonObject).participants = []),
    ],
    [
      'a planning window outside its options',
      'rest/create-room-request/with-settings.json',
      (d) => ((d.settings as JsonObject).planningMs = 45000),
    ],
    [
      'a focus longer than 90 minutes',
      'rest/create-room-request/with-settings.json',
      (d) => ((d.settings as JsonObject).focusMs = 5400001),
    ],
    ['a nickname longer than 24 characters', 'rest/join-room-request/basic.json', (d) => (d.nickname = 'x'.repeat(25))],
    ['an empty nickname', 'rest/join-room-request/basic.json', (d) => (d.nickname = '')],
    [
      'a reconnect token without its prefix',
      'rest/room-access/created.json',
      (d) => ((d.participant as JsonObject).reconnectToken = 'q8VZ0m3xJ5b6sR2kT9wY1nC4eH7aL0dF2gU5iO8pQ3s'),
    ],
    ['a problem without a code', 'rest/problem/nickname-taken.json', (d) => delete d.code],
    ['an external link that is not https', 'ws/server-message/room-snapshot.json', (d) => {
      const settings = (d.payload as JsonObject).settings as JsonObject;
      (settings.externalLink as JsonObject).url = 'http://discord.gg/abc123';
    }],
  ];

  it.each(cases)('%s', (_, name, mutate) => {
    const example = examples.find((e) => posix(relative(examplesDir, e.file)) === name)!;
    const data = exampleData(name);
    mutate(data);
    expect(validate(example.schemaPath, data, example.catalogKey).valid).toBe(false);
  });

  it('a skip without expectedPhaseSeq', () => {
    expect(validate('ws/client-commands.schema.json', { commandId: '0b9e5f2a-6c1d-4e8b-a3f7-9d2c1b0e4f68', payload: {} }, 'timer.skip').valid).toBe(false);
  });

  it('parameters on a command that takes none', () => {
    expect(
      validate('ws/client-commands.schema.json', { commandId: '0b9e5f2a-6c1d-4e8b-a3f7-9d2c1b0e4f68', payload: { force: true } }, 'timer.start').valid,
    ).toBe(false);
  });
});

describe('generated types', () => {
  it('declare each type once, under its schema title', () => {
    const generated = readFileSync(join(packageDir, 'src', 'generated', 'protocol.ts'), 'utf8');
    const numbered = [...generated.matchAll(/^export (?:type|interface) (\w*\d)\b/gm)].map((m) => m[1]);
    expect(numbered, 'a $ref with sibling keywords makes the generator duplicate a type').toEqual([]);
  });
});
