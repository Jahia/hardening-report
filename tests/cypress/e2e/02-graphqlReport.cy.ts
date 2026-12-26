import {createUser, deleteUser, grantRoles} from '@jahia/cypress';
import {CHECK_IDS, findCheck, readReport, readSettings, waitForReport} from '../support/hardening';

describe('Hardening report in GraphQL', () => {
    const siteKey = 'digitall';
    const reportQuery = 'graphql/query/hardeningReport.graphql';
    // A constant password: the spec does not test the password of the user.
    const editor = {username: `hardening-editor-${Date.now()}`, password: 'Hardening-e2e-editor-1'};

    before(() => {
        cy.apolloClient();
        createUser(editor.username, editor.password);
        grantRoles(`/sites/${siteKey}`, ['editor'], editor.username, 'USER');
    });

    beforeEach(() => {
        cy.apolloClient();
    });

    after(() => {
        cy.apolloClient();
        deleteUser(editor.username);
    });

    it('lists each check with its probe, its severity, its status and its message', () => {
        readReport().then(report => {
            expect(report.checks.map(check => check.id).sort()).to.deep.equal(CHECK_IDS);
            report.checks.forEach(check => {
                expect(check.probe).to.eq('Hardening' + check.id);
                expect(['LOW', 'MEDIUM', 'HIGH', 'CRITICAL']).to.include(check.severity);
                expect(['PASS', 'UNKNOWN', 'ERROR', 'WARN', 'FAIL']).to.include(check.status);
                expect(check.description, `the description of ${check.id}`).to.not.be.empty;
                expect(check.message, `the message of ${check.id}`).to.not.be.empty;
                // A check that failed to run (ERROR) says where to find the cause.
                if (['WARN', 'FAIL', 'ERROR'].includes(check.status)) {
                    expect(check.remediation, `the fix of ${check.id}`).to.not.be.empty;
                } else {
                    expect(check.remediation, `the fix of ${check.id}`).to.be.empty;
                }
            });
        });
    });

    it('runs each check on the test Jahia: no check has the status ERROR', () => {
        readReport().then(report => {
            const failedToRun = report.checks.filter(check => check.status === 'ERROR').map(check => `${check.id}: ${check.message}`);
            expect(failedToRun, 'the checks that failed to run').to.deep.equal([]);
        });
    });

    it('passes the checks that a Jahia in production mode meets with its default settings', () => {
        readReport().then(report => {
            const expected = ['OperatingMode', 'ApiSecurityProfile', 'CorsOrigins', 'CsrfGuard', 'GraphqlIntrospection', 'SessionCookieHttpOnly'];
            expected.forEach(id => {
                expect(findCheck(report, id).status, `the status of ${id}`).to.eq('PASS');
            });
        });
    });

    it('names a site that sends no enforced Content Security Policy', () => {
        readReport(true).then(report => {
            const check = findCheck(report, 'ContentSecurityPolicy');
            expect(check.status).to.eq('WARN');
            expect(check.message).to.contain(siteKey);
        });
    });

    it('reuses the report until a refresh is asked', () => {
        readReport().then(first => {
            readReport().then(second => {
                expect(second.checkedAt).to.eq(first.checkedAt);
            });
            // The module reuses a report that is less than one second old, even when a refresh is asked.
            waitForReport(report => Date.parse(report.checkedAt) > Date.parse(first.checkedAt), 'a report newer than the first one');
        });
    });

    it('gives the settings that the module applies, and every check of the module', () => {
        readSettings().then(settings => {
            expect(settings.cacheTtl).to.eq(300);
            expect(settings.maxHealth).to.eq('YELLOW');
            expect(settings.riskyModules).to.deep.equal(['extended-groovy-console', 'osgi-configurations-manager']);
            expect(settings.disabledChecks).to.deep.equal([]);
            expect(settings.unknownCheckIds).to.deep.equal([]);
            expect(settings.checks.map(check => check.id).sort()).to.deep.equal(CHECK_IDS);
            settings.checks.forEach(check => {
                expect(check.enabled, `the state of ${check.id}`).to.eq(true);
                expect(['LOW', 'MEDIUM', 'HIGH', 'CRITICAL']).to.include(check.severity);
                expect(check.description, `the description of ${check.id}`).to.not.be.empty;
            });
        });
    });

    it('does not run the checks for a reading of the settings', () => {
        readReport(true).then(first => {
            readSettings();
            readSettings();
            readReport().then(second => {
                expect(second.checkedAt).to.eq(first.checkedAt);
            });
        });
    });

    it('refuses the settings to an editor of a site', () => {
        cy.apolloClient(editor)
            .apollo({queryFile: 'graphql/query/hardeningSettings.graphql', errorPolicy: 'all'})
            .should((result: {errors?: readonly unknown[]; data?: unknown}) => {
                expect(result.errors, 'the errors of the answer').to.be.an('array').that.is.not.empty;
                expect(JSON.stringify(result.errors)).to.contain('Permission denied');
                expect(JSON.stringify(result.data || {})).to.not.contain('cacheTtl');
            });
    });

    it('refuses the report to a guest', () => {
        cy.fixture(reportQuery).then(query => {
            cy.request({
                method: 'POST',
                url: '/modules/graphql',
                body: {query, variables: {refresh: false}},
                failOnStatusCode: false
            }).then(response => {
                expect(response.body.errors, 'the errors of the answer').to.be.an('array').that.is.not.empty;
                expect(JSON.stringify(response.body.errors)).to.contain('Permission denied');
                expect(JSON.stringify(response.body)).to.not.contain('checkedAt');
            });
        });
    });

    it('refuses the report to an editor of a site', () => {
        cy.apolloClient(editor)
            .apollo({queryFile: reportQuery, variables: {refresh: false}, errorPolicy: 'all'})
            .should((result: {errors?: readonly unknown[]; data?: unknown}) => {
                expect(result.errors, 'the errors of the answer').to.be.an('array').that.is.not.empty;
                // A refusal, and not a failed sign-in of the editor.
                expect(JSON.stringify(result.errors)).to.contain('Permission denied');
                expect(JSON.stringify(result.data || {})).to.not.contain('checkedAt');
            });
    });
});
