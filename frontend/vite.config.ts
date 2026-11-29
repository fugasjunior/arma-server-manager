/// <reference types="vitest/config" />
import {defineConfig} from 'vite';
import react from '@vitejs/plugin-react';
import {fileURLToPath} from 'node:url';

const mock = (file: string) => fileURLToPath(new URL(`./__mocks__/${file}`, import.meta.url));

// https://vitejs.dev/config/
export default defineConfig({
    build: {
        outDir: 'build',
    },
    plugins: [react()],
    test: {
        environment: 'jsdom',
        globals: true,
        include: ['__tests__/**/*.test.{ts,tsx}'],
        setupFiles: ['./vitest.setup.ts'],
        // Report only (coverage/): no thresholds
        coverage: {
            provider: 'v8',
            reporter: ['text-summary', 'html'],
            include: ['src/**/*.{ts,tsx}'],
            exclude: ['src/api/generated/**'],
        },
        // CodeMirror needs browser layout APIs that jsdom lacks; tests get lightweight stand-ins
        alias: {
            '@uiw/react-codemirror': mock('reactCodemirrorMock.tsx'),
            '@codemirror/lang-json': mock('langJsonMock.ts'),
            '@codemirror/lang-cpp': mock('langCppMock.ts'),
            '@codemirror/view': mock('viewMock.ts'),
            '@codemirror/lint': mock('lintMock.ts'),
        },
    },
    server: {
        // Add proxy for API requests during development
        proxy: {
            '/api': {
                target: 'http://localhost:8080',
                changeOrigin: true,
                secure: false,
            },
            // Optional single sign-on (OIDC): login start and callback are handled by the backend.
            // changeOrigin stays false so the backend sees Host localhost:5173 and builds the default
            // redirect URI sent to the identity provider for the dev server (not for :8080).
            '/oauth2': {
                target: 'http://localhost:8080',
                changeOrigin: false,
                secure: false,
            },
            '/login/oauth2': {
                target: 'http://localhost:8080',
                changeOrigin: false,
                secure: false,
            },
        },
    },
});
