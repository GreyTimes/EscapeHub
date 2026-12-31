import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
    plugins: [react()],

    // Read the shared .env file from the repository root.
    envDir: '..',

    server: {
        host: 'localhost',
        port: 5173,
        strictPort: true
    },

    test: {
        environment: 'jsdom',
        globals: true,
        setupFiles: './src/test/setup.js',
        clearMocks: true,
        restoreMocks: true,
        include: [
            'src/**/*.{test,spec}.{js,jsx}'
        ]
    }
});
