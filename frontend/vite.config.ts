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
            // Optional single sign-on (OIDC): login start and callback are handled by the backend
            '/oauth2': {
                target: 'http://localhost:8080',
                changeOrigin: true,
                secure: false
            },
            '/login/oauth2': {
                target: 'http://localhost:8080',
                changeOrigin: true,
                secure: false
            }
        }
    }
})
