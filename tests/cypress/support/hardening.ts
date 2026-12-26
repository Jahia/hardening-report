// Helpers of the specs: they read the hardening report, the health check of Server Availability
// Manager (SAM) and the OSGi configurations of Jahia.

export const MODULE_PID = 'org.jahia.community.hardeningreport';

/** The ids of the checks of the module, sorted. The probe of a check is "Hardening" + its id. */
export const CHECK_IDS = [
    'ApiSecurityProfile',
    'ApiTokenExpiry',
    'ClusterOnlyModules',
    'ContentSecurityPolicy',
    'CorsOrigins',
    'CsrfGuard',
    'GraphqlIntrospection',
    'KarafSshConsole',
    'OperatingMode',
    'RiskyModules',
    'RootDirectLogin',
    'RootSecondFactor',
    'SessionCookieHttpOnly',
    'SessionCookieSecure'
];

export const PROBE_NAMES = CHECK_IDS.map(id => 'Hardening' + id);

export interface HardeningCheck {
    id: string;
    probe: string;
    severity: string;
    status: string;
    description: string;
    message: string;
    remediation: string;
}

export interface HardeningReport {
    checkedAt: string;
    checks: HardeningCheck[];
}

export interface HardeningSettings {
    cacheTtl: number;
    maxHealth: string;
    riskyModules: string[];
    disabledChecks: string[];
    unknownCheckIds: string[];
    checks: {id: string; severity: string; description: string; enabled: boolean}[];
}

export interface Probe {
    name: string;
    severity: string;
    status: {health: string; message: string};
}

const REPORT_QUERY = 'graphql/query/hardeningReport.graphql';

// The "then" of Cypress types a returned object as a jQuery set, so each helper below states the
// type of what it yields.
// A "then" callback that returns undefined yields the earlier subject, here the whole answer of
// the query. So a helper that yields a value returns null, never undefined, when it has no value.

/**
 * Reads the report as the current Apollo user. The command fails when the answer holds no report,
 * so that no assertion passes on the answer of a refused or failed query.
 */
export const readReport = (refresh = false): Cypress.Chainable<HardeningReport> =>
    cy.apollo({queryFile: REPORT_QUERY, variables: {refresh}}).then(result => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        const report = (result as any)?.data?.admin?.jahia?.hardeningReport;
        expect(report, 'the hardening report of the answer').to.be.an('object');
        return report as HardeningReport;
    }) as unknown as Cypress.Chainable<HardeningReport>;

export const findCheck = (report: HardeningReport, id: string): HardeningCheck => {
    const check = report.checks.filter(c => c.id === id)[0];
    expect(check, `the check ${id} of the report`).to.be.an('object');
    return check;
};

/**
 * Asks for a new report until it matches. Jahia applies a new setting a moment after the change,
 * and the module reuses a report that is less than one second old, so one reading can still show
 * the earlier state.
 */
export const waitForReport = (matches: (report: HardeningReport) => boolean, what: string): Cypress.Chainable<HardeningReport> => {
    let last: HardeningReport;
    return cy
        .waitUntil(
            () =>
                readReport(true).then(report => {
                    last = report;
                    return matches(report);
                }),
            {timeout: 60000, interval: 1000, errorMsg: `The report did not reach this state: ${what}`}
        )
        .then(() => last) as unknown as Cypress.Chainable<HardeningReport>;
};

/** Reads the settings that the module applies, as the current Apollo user. */
export const readSettings = (): Cypress.Chainable<HardeningSettings> =>
    cy.apollo({queryFile: 'graphql/query/hardeningSettings.graphql', fetchPolicy: 'no-cache'}).then(result => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        const settings = (result as any)?.data?.admin?.jahia?.hardeningReport?.settings;
        expect(settings, 'the settings of the answer').to.be.an('object');
        return settings as HardeningSettings;
    }) as unknown as Cypress.Chainable<HardeningSettings>;

/** Reads the settings until they match: Jahia applies a new configuration a moment after the change. */
export const waitForSettings = (matches: (settings: HardeningSettings) => boolean, what: string): Cypress.Chainable<HardeningSettings> => {
    let last: HardeningSettings;
    return cy
        .waitUntil(
            () =>
                readSettings().then(settings => {
                    last = settings;
                    return matches(settings);
                }),
            {timeout: 60000, interval: 1000, errorMsg: `The settings did not reach this state: ${what}`}
        )
        .then(() => last) as unknown as Cypress.Chainable<HardeningSettings>;
};

/** The tags of the axe rules that the screen of the module must meet: WCAG 2.2, levels A, AA and AAA. */
const AXE_TAGS = ['wcag2a', 'wcag2aa', 'wcag2aaa', 'wcag21a', 'wcag21aa', 'wcag22aa'];

/**
 * Runs axe in the browser on one element of the page, and fails when a rule is broken. The run
 * covers the colour contrast, which a unit test cannot compute. Call it with a viewport that shows
 * the whole element: axe computes no contrast for a text that is scrolled out of view.
 */
export const checkAccessibility = (selector: string): void => {
    cy.readFile('node_modules/axe-core/axe.min.js').then((source: string) => {
        cy.window()
            .then(win => {
                // eslint-disable-next-line @typescript-eslint/no-explicit-any
                const page = win as any;
                if (!page.axe) {
                    page.eval(source);
                }

                return page.axe.run(page.document.querySelector(selector), {runOnly: {type: 'tag', values: AXE_TAGS}});
            })
            .then(results => {
                // A contrast that axe cannot compute is no proof, so it counts as a broken rule. One case
                // is left out: a symbol with no letter, such as the mark of a status. axe measures no
                // symbol, and each symbol of the screen has the colours of the word beside it.
                // eslint-disable-next-line @typescript-eslint/no-explicit-any
                const isSymbol = (node: any) => node.any.length > 0 && node.any.every((check: any) => check.data?.messageKey === 'nonBmp');
                // eslint-disable-next-line @typescript-eslint/no-explicit-any
                const unproven = (results as any).incomplete
                    // eslint-disable-next-line @typescript-eslint/no-explicit-any
                    .filter((rule: any) => rule.id.indexOf('color-contrast') === 0)
                    // eslint-disable-next-line @typescript-eslint/no-explicit-any
                    .map((rule: any) => ({...rule, nodes: rule.nodes.filter((node: any) => !isSymbol(node))}))
                    // eslint-disable-next-line @typescript-eslint/no-explicit-any
                    .filter((rule: any) => rule.nodes.length > 0);
                // eslint-disable-next-line @typescript-eslint/no-explicit-any
                const broken = (results as any).violations.concat(unproven).map(
                    // eslint-disable-next-line @typescript-eslint/no-explicit-any
                    (violation: any) => `${violation.id}: ${violation.nodes.map((node: any) => `${node.target.join(' ')} (${node.failureSummary || node.any?.[0]?.message})`).join(' | ')}`
                );
                // One text, so that the report of the run names each rule and each element.
                expect(broken.join('\n'), `the accessibility rules that ${selector} breaks`).to.eq('');
            });
    });
};

export const statusOf = (report: HardeningReport, id: string): string | undefined => {
    const check = report.checks.filter(c => c.id === id)[0];
    return check ? check.status : undefined;
};

/** Reads one value of an OSGi configuration, null when the configuration has no such key. */
export const readConfigurationValue = (pid: string, key: string): Cypress.Chainable<string | null> =>
    cy.apollo({queryFile: 'graphql/query/configuration.graphql', variables: {pid}}).then(result => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        const properties = (result as any)?.data?.admin?.jahia?.configuration?.flatProperties;
        expect(properties, `the properties of the configuration ${pid}`).to.be.an('array');
        const found = (properties as {key: string; value: string}[]).filter(p => p.key === key)[0];
        return found ? found.value : null;
    }) as unknown as Cypress.Chainable<string | null>;

export const setConfigurationValue = (pid: string, name: string, value: string): Cypress.Chainable =>
    cy
        .apollo({
            mutationFile: 'graphql/mutation/setConfigurationValue.graphql',
            variables: {pid, name, value}
        })
        .then(result => {
            // eslint-disable-next-line @typescript-eslint/no-explicit-any
            expect((result as any)?.data?.admin?.jahia?.configuration, `the change of ${name} in ${pid}`).to.be.an('object');
        });

/** Reads the hardening probes of the health check through GraphQL, as the root user. */
export const readProbes = (severity: string): Cypress.Chainable<Probe[]> =>
    cy
        .apollo({
            queryFile: 'graphql/sam/healthStatus.graphql',
            variables: {severity, probeHealthFilter: null, probeNamesFilter: null}
        })
        .then(result => {
            // eslint-disable-next-line @typescript-eslint/no-explicit-any
            const probes = (result as any)?.data?.admin?.jahia?.healthCheck?.probes;
            expect(probes, 'the probes of the health check').to.be.an('array');
            return (probes as Probe[]).filter(probe => probe.name.indexOf('Hardening') === 0);
        }) as unknown as Cypress.Chainable<Probe[]>;

/**
 * Calls the health check as a monitoring tool does: over HTTP, with the answer status that a load
 * balancer reads. The answer covers the named probes only.
 */
export const requestHealthCheck = (probeNames: string[]): Cypress.Chainable<Cypress.Response<{status: {health: string}; probes: Probe[]}>> =>
    cy.request({
        url: `/modules/healthcheck?severity=LOW&includes=${probeNames.join(',')}`,
        auth: {username: 'root', password: Cypress.env('SUPER_USER_PASSWORD')},
        failOnStatusCode: false
    });
