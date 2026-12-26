import {defineConfig} from 'vitest/config';
import jahiaFederationPlugin from '@jahia/vite-federation-plugin';
import {fileURLToPath} from 'url';

const mock = (file: string) => fileURLToPath(new URL(`./src/javascript/__mocks__/${file}`, import.meta.url));

export default defineConfig(({mode}) => ({
    build: {
        outDir: 'src/main/resources/javascript/apps',
        emptyOutDir: true
    },
    // The federation plugin makes a production build of React and writes the files of the remote.
    // The unit tests (mode "test") need neither.
    plugins: mode === 'test' ? [] : [
        jahiaFederationPlugin({
            exposes: {
                './init': './src/javascript/init.js'
            }
        })
    ],
    test: {
        environment: 'jsdom',
        include: ['src/javascript/**/*.test.{js,jsx}'],
        setupFiles: ['./vitest.setup.js'],
        clearMocks: true,
        // moonstone imports a style sheet, which only the Vite pipeline can load.
        server: {deps: {inline: [/@jahia\/moonstone/]}},
        // The app-shell gives react-i18next at run time. The tests take the English locale file of the module.
        alias: [{find: /^react-i18next$/, replacement: mock('reactI18next.js')}],
        coverage: {
            provider: 'v8',
            reporter: ['text-summary', 'lcov'],
            reportsDirectory: 'coverage',
            include: ['src/javascript/**/*.{js,jsx}'],
            exclude: ['src/javascript/**/*.test.{js,jsx}', 'src/javascript/__mocks__/**'],
            thresholds: {lines: 80, branches: 80, functions: 80, statements: 80}
        }
    }
}));
