import {
    CHECK_IDS,
    findCheck,
    MODULE_PID,
    readConfigurationValue,
    readProbes,
    requestHealthCheck,
    setConfigurationValue,
    statusOf,
    waitForReport
} from '../support/hardening';

describe('Settings of the hardening report', () => {
    const apiSecurityPid = 'org.jahia.bundles.api.security';
    const corsKey = 'cors.allowed.origins';
    const defaultRiskyModules = 'extended-groovy-console,osgi-configurations-manager';
    const corsProbe = 'HardeningCorsOrigins';
    let corsOrigins: string | undefined;

    before(() => {
        cy.apolloClient();
        readConfigurationValue(apiSecurityPid, corsKey).then(value => {
            expect(value, `the value of ${corsKey} before the suite`).to.be.a('string');
            corsOrigins = value;
        });
    });

    beforeEach(() => {
        cy.apolloClient();
    });

    // Each test changes a setting: put the four settings back, then wait until the report shows it.
    afterEach(() => {
        cy.apolloClient();
        setConfigurationValue(MODULE_PID, 'disabledChecks', '');
        setConfigurationValue(MODULE_PID, 'riskyModules', defaultRiskyModules);
        setConfigurationValue(MODULE_PID, 'maxHealth', 'YELLOW');
        if (corsOrigins !== undefined) {
            setConfigurationValue(apiSecurityPid, corsKey, corsOrigins);
        }

        waitForReport(
            report => report.checks.length === CHECK_IDS.length && statusOf(report, 'CorsOrigins') === 'PASS' && statusOf(report, 'RiskyModules') === 'PASS',
            'the default settings'
        );
    });

    it('leaves a disabled check out of the report and of the health check', () => {
        setConfigurationValue(MODULE_PID, 'disabledChecks', 'KarafSshConsole');

        waitForReport(report => report.checks.length === CHECK_IDS.length - 1, 'one check less').then(report => {
            expect(report.checks.map(check => check.id)).to.not.include('KarafSshConsole');
        });
        cy.waitUntil(() => readProbes('LOW').then(probes => probes.length === CHECK_IDS.length - 1), {
            timeout: 60000,
            interval: 1000,
            errorMsg: 'The health check still holds the probe of the disabled check'
        });
        readProbes('LOW').then(probes => {
            expect(probes.map(probe => probe.name)).to.include('HardeningOperatingMode');
            expect(probes.map(probe => probe.name)).to.not.include('HardeningKarafSshConsole');
        });
    });

    it('warns about a started module of the riskyModules setting', () => {
        setConfigurationValue(MODULE_PID, 'riskyModules', 'graphql-dxm-provider');

        waitForReport(report => statusOf(report, 'RiskyModules') === 'WARN', 'RiskyModules warns').then(report => {
            expect(findCheck(report, 'RiskyModules').message).to.contain('graphql-dxm-provider');
        });
    });

    it('keeps the probe of a failed check YELLOW, and makes it RED only when maxHealth is RED', () => {
        setConfigurationValue(apiSecurityPid, corsKey, '*');
        waitForReport(report => statusOf(report, 'CorsOrigins') === 'FAIL', 'CorsOrigins fails');

        // With the default settings, a failed check does not change the answer status that a load balancer reads.
        requestHealthCheck([corsProbe]).then(response => {
            expect(response.status).to.eq(200);
            expect(response.body.probes.map(probe => probe.name)).to.deep.equal([corsProbe]);
            expect(response.body.probes[0].status.health).to.eq('YELLOW');
            expect(response.body.probes[0].status.message).to.contain(' Fix: ');
            expect(response.body.status.health).to.eq('YELLOW');
        });

        setConfigurationValue(MODULE_PID, 'maxHealth', 'RED');
        cy.waitUntil(() => requestHealthCheck([corsProbe]).then(response => response.status === 503), {
            timeout: 60000,
            interval: 1000,
            errorMsg: 'The health check did not answer 503 with maxHealth=RED'
        });
        requestHealthCheck([corsProbe]).then(response => {
            expect(response.status).to.eq(503);
            expect(response.body.probes[0].status.health).to.eq('RED');
        });
    });
});
