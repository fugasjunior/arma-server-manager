import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// https://vitejs.dev/config/
export default defineConfig({
    build: {
        outDir: 'build',
    },
    plugins: [react()],
    server: {
        // Add proxy for API requests during development
        proxy: {
            '/api': {
                target: 'http://localhost:8080',
                changeOrigin: true,
                secure: false
            },
            // Optional single sign-on (OIDC): login start and callback are handled by the backend.
            // changeOrigin stays false so the backend sees Host localhost:5173 and builds the default
            // redirect URI sent to the identity provider for the dev server (not for :8080).
            '/oauth2': {
                target: 'http://localhost:8080',
                changeOrigin: false,
                secure: false
            },
            '/login/oauth2': {
                target: 'http://localhost:8080',
                changeOrigin: false,
                secure: false
            }
        }
    }
})
