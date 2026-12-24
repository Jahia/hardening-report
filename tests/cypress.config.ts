import {defineConfig} from 'cypress';
import fs from 'fs';

// The first GraphQL call on a cold Jahia runs every probe of the health check and computes the
// first hardening report. On a loaded machine, the answer takes more than the 4 seconds that
// Cypress waits by default. "cy.apollo" has no timeout of its own and follows this one.
const DEFAULT_COMMAND_TIMEOUT_MS = 30000;

export default defineConfig({
    defaultCommandTimeout: DEFAULT_COMMAND_TIMEOUT_MS,
    reporter: 'cypress-multi-reporters',
    reporterOptions: {
        configFile: 'reporter-config.json'
    },
    screenshotsFolder: './results/screenshots',
    video: true, // In Cypress, videos are disabled by default
    videosFolder: './results/videos',
    viewportWidth: 1366,
    viewportHeight: 768,
    watchForFileChanges: false,
    e2e: {
        // We've imported your old cypress plugins here.
        // You may want to clean this up later by importing these.
        setupNodeEvents(on, config) {
            // Delete videos for tests that did not fail
            on('after:spec', (spec: Cypress.Spec, results: CypressCommandLine.RunResult) => {
                if (results && results.video) {
                    // Do we have failures for any retry attempts?
                    const failures = results.tests.some(test => test.attempts.some(attempt => attempt.state === 'failed'));
                    if (!failures) {
                        // Delete the video if the spec passed and no tests retried
                        fs.unlinkSync(results.video);
                    }
                }
            });
            // eslint-disable-next-line @typescript-eslint/no-var-requires
            return require('./cypress/plugins/index.js')(on, config);
        },
        excludeSpecPattern: '*.ignore.ts',
        baseUrl: 'http://localhost:8080'
    },
    env: {}
});
