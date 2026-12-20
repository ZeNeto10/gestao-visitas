import { fileURLToPath } from 'node:url'
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vitest/config'
import { phoneServer } from './scripts/phoneServer'

export default defineConfig(({ mode }) => ({
  plugins: [react(), tailwindcss()],
  resolve: {
    alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) },
  },
  server: {
    // O navegador fala só com o Vite, que repassa à API: em desenvolvimento, o CORS não é necessário
    proxy: { '/api': process.env.API_URL ?? 'http://localhost:8080' },
    // npm run dev:celular: na rede local e com HTTPS, para testar a localização no iPhone
    ...(mode === 'celular' && phoneServer()),
  },
  test: {
    environment: 'jsdom',
    setupFiles: ['./src/test/setup.ts'],
    restoreMocks: true,
    // Os horários aparecem no fuso do navegador
    env: { TZ: 'America/Sao_Paulo' },
    coverage: {
      include: ['src/**/*.{ts,tsx}'],
      exclude: ['src/main.tsx', 'src/test/**'],
      thresholds: {
        lines: 80,
        // Erros, sessão e permissões não podem ter caminho sem teste
        'src/shared/api/**': { 100: true },
        'src/features/auth/**': { 100: true },
        'src/app/{access,guards,queryClient}.{ts,tsx}': { 100: true },
      },
    },
  },
}))
