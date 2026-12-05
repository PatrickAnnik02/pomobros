// Generates src/generated/protocol.ts from the JSON Schemas (ADR 0012). With --check it only
// compares, and fails if the committed file is out of date (CI and `make test` run it that way).
//
// Every schema is compiled through one virtual root that references them all, so a type used by
// several schemas (Timer, Participant…) is declared once. Each named type comes from a schema
// "title".
import { readdir, readFile, writeFile } from 'node:fs/promises';
import { dirname, join, relative } from 'node:path';
import { fileURLToPath } from 'node:url';
import { compile } from 'json-schema-to-typescript';

const packageDir = join(dirname(fileURLToPath(import.meta.url)), '..');
const schemasDir = join(packageDir, 'schemas');
const outputFile = join(packageDir, 'src', 'generated', 'protocol.ts');
const ROOT_TITLE = 'ProtocolIndex';

async function schemaFiles(dir) {
  const entries = await readdir(dir, { withFileTypes: true });
  const files = await Promise.all(
    entries.map((entry) => {
      const path = join(dir, entry.name);
      if (entry.isDirectory()) return schemaFiles(path);
      return entry.name.endsWith('.schema.json') ? [path] : [];
    }),
  );
  return files.flat().sort();
}

async function generate() {
  const files = await schemaFiles(schemasDir);
  const properties = {};
  for (const file of files) {
    const schema = JSON.parse(await readFile(file, 'utf8'));
    const path = relative(schemasDir, file).split('\\').join('/');
    // Schemas with a type of their own are referenced whole; collections of $defs, def by def.
    if (schema.type || schema.oneOf) {
      properties[schema.title] = { $ref: `./${path}` };
    }
    for (const name of Object.keys(schema.$defs ?? {})) {
      properties[`${schema.title}.${name}`] = { $ref: `./${path}#/$defs/${name}` };
    }
  }
  const root = {
    $schema: 'https://json-schema.org/draft/2020-12/schema',
    title: ROOT_TITLE,
    type: 'object',
    additionalProperties: false,
    properties,
  };
  const ts = await compile(root, ROOT_TITLE, {
    cwd: schemasDir,
    bannerComment: [
      '/* eslint-disable */',
      '/**',
      ' * GENERATED FILE: do not edit. Source: packages/protocol/schemas.',
      ' * Regenerate with `make protocol` (pnpm --filter @pomobros/protocol generate).',
      ' */',
    ].join('\n'),
    additionalProperties: false,
    strictIndexSignatures: true,
    format: true,
  });
  // The virtual root only gathers the schemas; it is not part of the contract.
  const rootDeclaration = new RegExp(`export interface ${ROOT_TITLE} \\{[\\s\\S]*?\\n\\}\\n`);
  if (!rootDeclaration.test(ts)) {
    throw new Error(`could not find the ${ROOT_TITLE} declaration to drop it`);
  }
  return ts.replace(rootDeclaration, '');
}

const generated = await generate();
if (process.argv.includes('--check')) {
  const committed = await readFile(outputFile, 'utf8').catch(() => '');
  if (committed !== generated) {
    console.error(`${relative(process.cwd(), outputFile)} is out of date: run \`make protocol\` and commit it.`);
    process.exit(1);
  }
  console.log('Generated types are up to date.');
} else {
  await writeFile(outputFile, generated);
  console.log(`Wrote ${relative(process.cwd(), outputFile)}.`);
}
