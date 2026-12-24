import {createUser, deleteUser, grantRoles} from '@jahia/cypress';
import {CHECK_IDS, findCheck, readReport} from '../support/hardening';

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
                expect(['PASS', 'UNKNOWN', 'WARN', 'FAIL']).to.include(check.status);
                expect(check.description, `the description of ${check.id}`).to.not.be.empty;
                expect(check.message, `the message of ${check.id}`).to.not.be.empty;
                if (check.status === 'WARN' || check.status === 'FAIL') {
                    expect(check.remediation, `the fix of ${check.id}`).to.not.be.empty;
                } else {
                    expect(check.remediation, `the fix of ${check.id}`).to.be.empty;
                }
            });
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
            readReport(true).then(third => {
                expect(Date.parse(third.checkedAt)).to.be.greaterThan(Date.parse(first.checkedAt));
            });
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
