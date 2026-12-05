// Conventional Commits 1.0.0 with the repository's closed scope list.
// See ADR 0025 and SPEC §2, "Convenciones del repositorio".

/** @type {import('@commitlint/types').UserConfig} */
export default {
  extends: ['@commitlint/config-conventional'],
  rules: {
    'type-enum': [
      2,
      'always',
      ['feat', 'fix', 'docs', 'refactor', 'perf', 'test', 'build', 'ci', 'chore', 'style', 'revert'],
    ],
    'scope-enum': [
      2,
      'always',
      ['server', 'web', 'protocol', 'infra', 'docs', 'adr', 'deps', 'repo'],
    ],
    'header-max-length': [2, 'always', 72],
    'body-max-line-length': [2, 'always', 100],
  },
};
