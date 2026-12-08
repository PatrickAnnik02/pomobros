// Vitest setup: DOM matchers, accessibility matcher, the es catalog, and a clean DOM per test.
import '@testing-library/jest-dom/vitest';
import { cleanup } from '@testing-library/react';
import { toHaveNoViolations } from 'jest-axe';
import { afterEach, expect } from 'vitest';
import '../i18n/index.ts';

expect.extend(toHaveNoViolations);

afterEach(() => {
  cleanup();
});
