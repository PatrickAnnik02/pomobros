import 'vitest';

// The jest-axe matcher registered in setup.ts.
declare module 'vitest' {
  interface Assertion {
    toHaveNoViolations(): void;
  }
}
