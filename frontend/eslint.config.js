import js from '@eslint/js';
import reactHooks from 'eslint-plugin-react-hooks';
import reactRefresh from 'eslint-plugin-react-refresh';
import globals from 'globals';
import tseslint from 'typescript-eslint';

/** Refuses the imports whose path matches, and says why; the screens of an area are only for the router. */
function refuseImports(regex, message) {
  return {
    'no-restricted-imports': [
      'error',
      { patterns: [{ regex: `${regex}|/(adminApp|customerSpace|publicSite)$`, message }] },
    ],
  };
}

/** From the files of a feature, refuses the imports of any other feature than the given ones. */
function onlyFeatures(allowed, message) {
  const other = `(?!(${allowed.join('|')})/)`;
  return refuseImports(`^\\.\\./(?!\\.\\./)${other}|/feature/${other}`, message);
}

/** The features of each area open to others than the administrators, and those that every area may use. */
const PUBLIC_SITE = ['home', 'callbackform', 'legal'];
const CUSTOMER_SPACE = ['customersignin', 'customerspace'];
const SHARED_FEATURES = ['auth', 'address'];

export default tseslint.config(
  { ignores: ['dist', 'coverage', 'src/api/schema.ts', '**/*.module.css.d.ts'] },
  {
    files: ['**/*.{ts,tsx}'],
    extends: [js.configs.recommended, ...tseslint.configs.strictTypeChecked, ...tseslint.configs.stylisticTypeChecked],
    languageOptions: {
      globals: globals.browser,
      parserOptions: {
        projectService: true,
        tsconfigRootDir: import.meta.dirname,
      },
    },
    plugins: {
      'react-hooks': reactHooks,
      'react-refresh': reactRefresh,
    },
    rules: {
      ...reactHooks.configs.recommended.rules,
      'react-refresh/only-export-components': ['error', { allowConstantExport: true }],
    },
  },
  // The areas of the front end (docs/ARCHITECTURE.md): what a visitor or a customer downloads holds nothing of the
  // administrators' app.
  {
    files: PUBLIC_SITE.map((feature) => `src/feature/${feature}/**`),
    rules: onlyFeatures(
      [...PUBLIC_SITE, ...SHARED_FEATURES],
      'The public site only uses its own features, auth and address: move what is shared to ui/ or common/.',
    ),
  },
  {
    files: CUSTOMER_SPACE.map((feature) => `src/feature/${feature}/**`),
    rules: onlyFeatures(
      [...CUSTOMER_SPACE, ...SHARED_FEATURES],
      'The customer space only uses its own features, auth and address: move what is shared to ui/ or common/.',
    ),
  },
  {
    files: SHARED_FEATURES.map((feature) => `src/feature/${feature}/**`),
    rules: onlyFeatures(SHARED_FEATURES, 'Every area uses this feature: it only uses auth and address.'),
  },
  {
    files: ['src/ui/**', 'src/common/**', 'src/api/**'],
    rules: refuseImports('/feature/', 'Every area uses this folder: it uses no feature.'),
  },
  {
    files: ['src/App.tsx'],
    rules: refuseImports(
      '/feature/(?!.*Paths?$)',
      'The router only imports addresses: a screen is downloaded with its area (publicSite.ts, customerSpace.ts, adminApp.ts).',
    ),
  },
  {
    files: ['eslint.config.js'],
    extends: [tseslint.configs.disableTypeChecked],
  },
);
