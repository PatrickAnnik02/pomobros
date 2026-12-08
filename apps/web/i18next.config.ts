import { defineConfig } from 'i18next-cli';

// Key extraction (SPEC §7.1, ADR 0016): `i18next-cli extract --ci` fails if a key used in the code
// is missing from the `es` catalog or if the catalog has keys nobody uses.
export default defineConfig({
  locales: ['es'],
  extract: {
    input: ['src/**/*.{ts,tsx}'],
    ignore: ['src/**/*.test.{ts,tsx}', 'src/test/**'],
    output: 'src/i18n/locales/{{language}}/{{namespace}}.json',
    defaultNS: 'common',
    nsSeparator: ':',
    keySeparator: '.',
    removeUnusedKeys: true,
    sort: true,
    indentation: 2,
    // Error messages are looked up by the server's code (`errors:<CODE>`), so no literal key in the
    // code names them; a test checks that the catalog matches the protocol's error codes.
    preservePatterns: ['errors:*'],
  },
});
