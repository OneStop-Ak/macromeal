import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import { VitePWA } from 'vite-plugin-pwa'

export default defineConfig({
  plugins: [
    react(),
    // Installable on a phone and able to show a cached menu with no signal.
    // A gym basement is exactly where someone wants to check a macro.
    VitePWA({
      registerType: 'autoUpdate',
      workbox: {
        navigateFallbackDenylist: [/^\/api\//],
        // Only the public menu is kept for offline use, never account data.
        runtimeCaching: [{
          urlPattern: ({ url }) => url.pathname.startsWith('/api/menu'),
          handler: 'NetworkFirst',
          options: { cacheName: 'menu', networkTimeoutSeconds: 4, expiration: { maxAgeSeconds: 7 * 24 * 60 * 60 } },
        }],
      },
      manifest: {
        name: 'MacroMeal',
        short_name: 'MacroMeal',
        description: 'Know what you eat. Hit your goals.',
        theme_color: '#2E7D32',
        background_color: '#ffffff',
        display: 'standalone',
        start_url: '/',
      },
    }),
  ],
  server: {
    port: 5173,
    proxy: { '/api': { target: 'http://localhost:8080', changeOrigin: true } },
  },
})
