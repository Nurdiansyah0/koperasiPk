import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'
import { VitePWA } from 'vite-plugin-pwa'
import path from 'path'

// https://vitejs.dev/config/
export default defineConfig({
  plugins: [
    react(),
    tailwindcss(),
    VitePWA({
      registerType: 'autoUpdate',
      devOptions: {
        enabled: false,
      },
      includeAssets: ['favicon.svg', 'Logo.svg', 'robots.txt'],
      manifest: {
        name: 'Koperasi Karyawan PKPPK BTH',
        short_name: 'Koperasi PKPPK',
        description: 'Sistem Informasi & Kasir Koperasi Karyawan PKPPK BTH',
        theme_color: '#0f172a',
        background_color: '#0f172a',
        display: 'standalone',
        orientation: 'portrait',
        start_url: '/',
        icons: [
          {
            src: '/Logo.svg',
            sizes: '192x192 512x512',
            type: 'image/svg+xml',
            purpose: 'any maskable',
          },
        ],
      },
      workbox: {
        importScripts: ['/push-sw.js'],
        navigateFallback: '/index.html',
        navigateFallbackAllowlist: [/^(?!\/(api|laravel)).*$/],
        cleanupOutdatedCaches: true,
        globPatterns: ['**/*.{js,css,html,svg,png,ico,woff,woff2}'],
        runtimeCaching: [
          {
            urlPattern: ({ request, url }) =>
              request.method === 'GET' &&
              (url.pathname.includes('/barang') || url.pathname.includes('/paket-belanja')),
            handler: 'NetworkFirst',
            options: {
              cacheName: 'catalog-cache-v2',
              expiration: {
                maxEntries: 50,
                maxAgeSeconds: 60 * 5,
              },
              cacheableResponse: {
                statuses: [0, 200],
              },
            },
          },
        ],
      },
    }),
  ],
  resolve: {
    alias: {
      '@': path.resolve(import.meta.dirname, './src'),
    },
  },
  optimizeDeps: {
    include: [
      'react',
      'react-dom',
      'react-router-dom',
      'lucide-react',
      'axios',
      'zustand',
      'react-hot-toast',
      'clsx',
      'tailwind-merge'
    ],
  },
  server: {
    host: '0.0.0.0', // Exposes network IP so mobile phones can connect over Wi-Fi
    port: 5173,
    proxy: {
      // All /laravel and /api traffic goes to the Laravel backend (port 8000)
      '/laravel': {
        target: 'http://127.0.0.1:8000',
        changeOrigin: true,
      },
      '/api': {
        target: 'http://127.0.0.1:8000',
        changeOrigin: true,
      },
    },
  },
  build: {
    outDir: '../public_html',
    emptyOutDir: false,
    chunkSizeWarningLimit: 500,
    // Vite 8 pakai rolldown+oxc secara default (lebih cepat dari esbuild)
    rollupOptions: {
      output: {
        manualChunks(id) {
          if (id.includes('node_modules')) {
            // React core — kritikal, cache lama
            if (
              id.includes('/react/') ||
              id.includes('/react-dom/') ||
              id.includes('/react-router') ||
              id.includes('/scheduler/')
            ) {
              return 'vendor-react'
            }
            // Lucide icons — besar, jarang berubah
            if (id.includes('lucide-react')) {
              return 'vendor-icons'
            }
            // State & HTTP
            if (id.includes('axios') || id.includes('zustand')) {
              return 'vendor-core'
            }
            // Sisanya (react-hot-toast, clsx, dll)
            return 'vendor-libs'
          }

          // Kelompokkan halaman per role agar bundle role lain tidak dimuat
          if (id.includes('/pages/admin/')) return 'pages-admin'
          if (id.includes('/pages/kasir/')) return 'pages-kasir'
          if (id.includes('/pages/anggota/')) return 'pages-anggota'
        },
      },
    },
  },
})

