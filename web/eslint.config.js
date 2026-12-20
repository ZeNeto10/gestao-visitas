import js from '@eslint/js'
import prettier from 'eslint-config-prettier'
import jsxA11y from 'eslint-plugin-jsx-a11y'
import reactHooks from 'eslint-plugin-react-hooks'
import reactRefresh from 'eslint-plugin-react-refresh'
import { defineConfig, globalIgnores } from 'eslint/config'
import globals from 'globals'
import tseslint from 'typescript-eslint'

/** Direção das dependências: app usa features e shared; features usam shared; shared não conhece nenhuma das duas. */
const forbidImports = (patterns, message) => ({
  'no-restricted-imports': ['error', { patterns: [{ group: patterns, message }] }],
})

export default defineConfig([
  globalIgnores(['dist', 'coverage', 'src/shared/api/schema.d.ts']),
  js.configs.recommended,
  {
    files: ['**/*.{ts,tsx}'],
    extends: [tseslint.configs.strictTypeChecked, tseslint.configs.stylisticTypeChecked],
    languageOptions: { parserOptions: { projectService: true } },
  },
  {
    files: ['src/**/*.{ts,tsx}'],
    extends: [
      jsxA11y.flatConfigs.strict,
      reactHooks.configs.flat.recommended,
      reactRefresh.configs.vite,
    ],
    languageOptions: { globals: globals.browser },
  },
  {
    files: ['src/**'],
    ignores: ['src/shared/api/client.ts'],
    rules: {
      'no-restricted-globals': [
        'error',
        { name: 'fetch', message: 'Chame a API pelo cliente gerado, em shared/api/client.' },
      ],
    },
  },
  {
    files: ['src/shared/**'],
    rules: forbidImports(
      ['@/app/*', '@/features/*', '**/app/*', '**/features/*'],
      'shared não pode conhecer app nem features.',
    ),
  },
  {
    files: ['src/features/**'],
    rules: forbidImports(['@/app/*', '**/app/*'], 'features não podem depender de app.'),
  },
  prettier,
])
