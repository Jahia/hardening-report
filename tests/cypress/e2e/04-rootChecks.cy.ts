describe('Checks of the root account', () => {
    const script = 'groovy/verifyRootChecks.groovy';

    // The script runs on the server in one request. It sets rootLogin = deny in jahia-sudo, then
    // enforces a factor in the MFA modules, and each of the two settings refuses a new request of
    // root. So the script reads the two checks itself and puts both settings back before it ends.
    it('follow the settings of jahia-sudo and of the MFA modules', () => {
        cy.runProvisioningScript({
            script: {fileContent: `- executeScript: "${script}"`, type: 'application/yaml'},
            files: [{fileName: script, type: 'text/plain', encoding: 'utf-8'}],
            requestOptions: {timeout: 300000}
        }).then(result => {
            // Jahia answers ".failed" when the script throws, which it does for a wrong reading.
            expect(result, 'the result of the script').to.deep.equal(['.installed']);
        });
    });
});
