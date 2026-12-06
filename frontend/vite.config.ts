import react from '@vitejs/plugin-react';
import { defineConfig } from 'vitest/config';

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    // The back end runs on port 8080 in development (`./gradlew :backend:bootRun`). The Google sign-in goes
    // through the back end too, so that the session cookie belongs to this origin. The Host header is kept, so that
    // the back end tells Google to come back to this address and not to port 8080.
    proxy: Object.fromEntries(
      ['/api', '/oauth2', '/login/oauth2'].map((path) => [
        path,
        { target: 'http://localhost:8080', changeOrigin: false },
      ]),
    ),
  },
  test: {
    environment: 'jsdom',
    globals: true,
    setupFiles: ['src/test/setup.ts'],
    // The agenda shows times in the browser's time zone: the tests run in the one of the users, whatever the machine.
    env: { TZ: 'Europe/Paris' },
    // Test coverage, measured on every test run; `npm test` fails below the minimum (see docs/CONVENTIONS.md).
    coverage: {
      enabled: true,
      provider: 'v8',
      include: ['src/**/*.{ts,tsx}'],
      exclude: [
        'src/**/*.test.{ts,tsx}',
        'src/test/**',
        'src/**/*.d.ts',
        // Generated from the OpenAPI contract.
        'src/api/schema.ts',
        // Entry point: only mounts the app into the page.
        'src/main.tsx',
      ],
      // json-summary: read by CI for the run summary and the README badge.
      reporter: ['text-summary', 'html', 'json-summary'],
      thresholds: {
        lines: 80,
      },
    },
  },
});
