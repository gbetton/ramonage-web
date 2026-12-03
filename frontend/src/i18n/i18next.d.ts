import type { defaultNS, resources } from './i18n';

// Types the translation keys: a missing key fails the TypeScript build.
declare module 'i18next' {
  interface CustomTypeOptions {
    defaultNS: typeof defaultNS;
    resources: (typeof resources)['fr'];
  }
}
