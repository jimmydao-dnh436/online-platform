import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'
import { defineConfig, loadEnv } from 'vite'

// https://vite.dev/config/
export default defineConfig(({ mode }) => {
  // Only the presence of the variable is checked; its value is never printed.
  const env = loadEnv(mode, process.cwd(), 'VITE_')
  if (mode === 'production' && !env.VITE_API_BASE_URL) {
    // config.ts falls back to http://localhost:8080/api/v1, which is wrong for any deployed build.
    // A warning (not an error) keeps local `npm run build` and CI smoke builds working.
    console.warn(
      '\n[warn] VITE_API_BASE_URL is not set: this production build will call the ' +
        'localhost development API. Set it (Vercel setting or Docker build arg) before deploying.\n',
    )
  }

  return {
    plugins: [react(), tailwindcss()],
    // public/sw.js reads this list to cache every chunk, including lazy ones, when it installs.
    build: { manifest: 'asset-manifest.json' },
  }
})
