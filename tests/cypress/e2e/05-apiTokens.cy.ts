import {findCheck, statusOf, waitForReport} from '../support/hardening';

interface PersonalApiToken {
    key: string;
    state: string;
    expireAt: string | null;
}

describe('Check of the personal API tokens', () => {
    const checkId = 'ApiTokenExpiry';
    const userId = 'root';
    // The hooks delete the token of root that has this name, and no other token.
    const tokenName = 'hardening-report-e2e-no-expiry';

    /**
     * Reads the token of the spec, null when root has no token with this name. The callback never
     * returns undefined: Cypress then yields the earlier subject, which is the whole answer.
     */
    const readToken = (): Cypress.Chainable<PersonalApiToken | null> =>
        cy.apollo({queryFile: 'graphql/query/personalApiTokenByName.graphql', variables: {userId, tokenName}}).then(result => {
            // eslint-disable-next-line @typescript-eslint/no-explicit-any
            const tokens = (result as any)?.data?.admin?.personalApiTokens;
            expect(tokens, 'the answer of the token query').to.be.an('object');
            const token = tokens.tokenByUserAndName;
            return token ? (token as PersonalApiToken) : null;
        }) as unknown as Cypress.Chainable<PersonalApiToken | null>;

    /** Deletes the token of the spec when root has it, then waits until the check passes. */
    const deleteTokenAndWaitForPass = () => {
        readToken().then(token => {
            if (token === null) {
                return;
            }

            expect(token.key, 'the key of the token of the spec').to.be.a('string').that.is.not.empty;
            cy.apollo({mutationFile: 'graphql/mutation/deletePersonalApiToken.graphql', variables: {key: token.key}}).then(result => {
                // eslint-disable-next-line @typescript-eslint/no-explicit-any
                expect((result as any)?.data?.admin?.personalApiTokens?.deleteToken, 'the deletion of the token').to.eq(true);
            });
        });
        waitForReport(report => statusOf(report, checkId) === 'PASS', `${checkId} passes: no active token of the Jahia is without an expiry date`);
    };

    // A run that stopped before its end can leave the token: remove it before the test.
    before(() => {
        cy.apolloClient();
        deleteTokenAndWaitForPass();
    });

    beforeEach(() => {
        cy.apolloClient();
    });

    // The hook runs also when the test fails, so the token does not stay.
    after(() => {
        cy.apolloClient();
        deleteTokenAndWaitForPass();
    });

    it('warns about an active token of root that has no expiry date, and counts it', () => {
        // The answer holds the token itself: the log and the assertion do not show it.
        cy.apollo({
            mutationFile: 'graphql/mutation/createPersonalApiToken.graphql',
            variables: {name: tokenName, state: 'ACTIVE'},
            log: false
        }).then(result => {
            // eslint-disable-next-line @typescript-eslint/no-explicit-any
            const created = (result as any)?.data?.admin?.personalApiTokens?.createToken;
            expect(typeof created === 'string' && created.length > 0, 'the mutation gave a new token').to.eq(true);
        });
        readToken().then(token => {
            expect(token, 'the token of the spec').to.not.eq(null);
            expect(token.state).to.eq('ACTIVE');
            expect(token.expireAt, 'the expiry date of the token').to.eq(null);
        });

        waitForReport(report => statusOf(report, checkId) === 'WARN', `${checkId} warns`).then(report => {
            const check = findCheck(report, checkId);
            expect(check.message).to.contain('1 active tokens have no expiry date');
            expect(check.remediation, `the fix of ${checkId}`).to.not.be.empty;
        });
    });
});
