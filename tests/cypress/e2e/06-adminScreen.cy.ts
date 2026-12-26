import {createUser, deleteUser, grantRoles} from '@jahia/cypress';
import {
    CHECK_IDS,
    checkAccessibility,
    MODULE_PID,
    readReport,
    readSettings,
    setConfigurationValue,
    waitForReport,
    waitForSettings
} from '../support/hardening';

describe('Screen of the hardening report in the administration', () => {
    const screenUrl = '/jahia/administration/hardeningReport';
    const screen = '#hr-screen';
    const defaultRiskyModules = 'extended-groovy-console,osgi-configurations-manager';
    const statuses = ['PASS', 'UNKNOWN', 'ERROR', 'WARN', 'FAIL'];
    // A viewport that shows a whole tab: axe computes no contrast for a text that is scrolled out of view.
    const TALL_VIEWPORT = 5000;
    // A value of the run, not a constant: the spec does not test the password of the user.
    const editor = {username: `hardening-screen-editor-${Date.now()}`, password: `Hr-${Date.now()}-aA1!`};

    const countOf = (report: {checks: {status: string}[]}, status: string) => report.checks.filter(check => check.status === status).length;

    // Counts the GraphQL requests of the screen by the name of their operation.
    const countOperations = (): Record<string, number> => {
        const counts: Record<string, number> = {};
        cy.intercept('POST', '**/modules/graphql', request => {
            [].concat(request.body).forEach((operation: {operationName?: string}) => {
                const name = operation?.operationName || 'unnamed';
                counts[name] = (counts[name] || 0) + 1;
            });
        });
        return counts;
    };

    const openScreen = () => {
        cy.login();
        cy.visit(screenUrl);
        cy.get(screen, {timeout: 60000}).should('be.visible');
        cy.get(`${screen} table tbody tr`, {timeout: 60000}).should('have.length.greaterThan', 0);
    };

    const openSettings = () => {
        cy.get(screen).contains('[role="tab"]', 'Settings').click();
        cy.get('#hr-cache-ttl', {timeout: 60000}).should('be.visible');
    };

    const restoreSettings = () => {
        cy.apolloClient();
        setConfigurationValue(MODULE_PID, 'disabledChecks', '');
        setConfigurationValue(MODULE_PID, 'riskyModules', defaultRiskyModules);
        setConfigurationValue(MODULE_PID, 'maxHealth', 'YELLOW');
        setConfigurationValue(MODULE_PID, 'cacheTtl', '300');
        waitForSettings(
            settings =>
                settings.disabledChecks.length === 0 &&
                settings.riskyModules.length === 2 &&
                settings.maxHealth === 'YELLOW' &&
                settings.cacheTtl === 300,
            'the default settings'
        );
        waitForReport(report => report.checks.length === CHECK_IDS.length, 'every check in the report');
    };

    before(() => {
        cy.apolloClient();
        createUser(editor.username, editor.password);
        grantRoles('/sites/digitall', ['editor'], editor.username, 'USER');
    });

    beforeEach(() => {
        cy.apolloClient();
    });

    afterEach(() => {
        restoreSettings();
    });

    after(() => {
        cy.apolloClient();
        deleteUser(editor.username);
    });

    describe('the report', () => {
        it('shows the report first, with one row for each check', () => {
            openScreen();

            // The page of Jahia also holds the title of an error page, which is hidden.
            cy.get('h1').filter(':visible').should('have.length', 1).and('have.text', 'Hardening report');
            cy.contains('.moonstone-secondaryNav_wrapper [role="treeitem"], .moonstone-secondaryNav_wrapper li', 'Hardening report').should('be.visible');
            cy.get(screen).contains('[role="tab"]', 'Report').should('have.attr', 'aria-selected', 'true');
            cy.get(`${screen} table tbody th[scope="row"] span:first-child`).then(cells => {
                expect([...cells].map(cell => cell.textContent).sort()).to.deep.equal(CHECK_IDS);
            });
            cy.screenshot('hardening-report-tab', {capture: 'fullPage'});
        });

        it('shows the statuses and the global status of the GraphQL report', () => {
            openScreen();

            readReport().then(report => {
                const worst = statuses[Math.max(...report.checks.map(check => statuses.indexOf(check.status)))];
                cy.contains(`${screen} h2`, 'Global status').parent().find('p').first().should('contain.text', worst);
                report.checks.forEach(check => {
                    cy.contains(`${screen} table tbody tr`, check.id).find('td').eq(1).should('contain.text', check.status);
                });
                statuses.forEach(status => {
                    cy.contains(`${screen} ul li`, status).children('span').last().should('have.text', String(countOf(report, status)));
                });
            });
        });

        it('runs the checks on request', () => {
            openScreen();

            cy.get(`${screen} time`)
                .invoke('attr', 'datetime')
                .then(before => {
                    // The module reuses a report that is less than one second old.
                    // eslint-disable-next-line cypress/no-unnecessary-waiting
                    cy.wait(1500);
                    cy.contains(`${screen} button`, 'Run the checks now').click();
                    cy.contains(`${screen} output`, 'The report is up to date.', {timeout: 60000}).should('be.visible');
                    cy.get(`${screen} time`)
                        .invoke('attr', 'datetime')
                        .should(after => {
                            expect(Date.parse(after as string)).to.be.greaterThan(Date.parse(before as string));
                        });
                });
        });

        it('is never wider than the page, so no part of the report needs a horizontal scroll', () => {
            [1366, 1024].forEach(width => {
                cy.viewport(width, 768);
                openScreen();

                cy.window().then(win => {
                    cy.get(screen).then($screen => {
                        expect($screen[0].getBoundingClientRect().right, `right edge of the screen at ${width} px`).to.be.at.most(win.innerWidth);
                    });
                    cy.get(`${screen} table`).then($table => {
                        const page = $table.closest(screen)[0].getBoundingClientRect();
                        expect($table[0].getBoundingClientRect().right, `right edge of the table at ${width} px`).to.be.at.most(page.right);
                    });
                });
            });
        });

        it('meets the accessibility rules of WCAG 2.2 that axe checks, level AAA included', () => {
            cy.viewport(1366, TALL_VIEWPORT);
            openScreen();

            checkAccessibility(screen);
        });

        it('reads the report and the settings one time each, and sends no request while the page waits', () => {
            const counts = countOperations();
            openScreen();
            openSettings();

            // A page with a request loop sends many requests in this time.
            // eslint-disable-next-line cypress/no-unnecessary-waiting
            cy.wait(5000);
            cy.then(() => {
                expect(counts.HardeningReport, 'the requests of the report').to.eq(1);
                expect(counts.HardeningReportSettings, 'the requests of the settings').to.eq(1);
            });
        });
    });

    describe('the settings', () => {
        it('shows the settings that the module applies', () => {
            openScreen();
            openSettings();

            cy.get('#hr-cache-ttl').should('have.value', '300');
            cy.get('#hr-health-YELLOW').should('be.checked');
            cy.get('#hr-risky-modules').should('have.value', 'extended-groovy-console\nosgi-configurations-manager');
            CHECK_IDS.forEach(id => {
                cy.get(`#hr-check-${id}`).should('be.checked');
            });
            cy.screenshot('hardening-settings-tab', {capture: 'fullPage'});
        });

        it('meets the accessibility rules of WCAG 2.2 that axe checks, level AAA included', () => {
            cy.viewport(1366, TALL_VIEWPORT);
            openScreen();
            openSettings();

            checkAccessibility(screen);
        });

        it('moves between the tabs with the arrow keys', () => {
            openScreen();

            cy.get(screen).contains('[role="tab"]', 'Report').focus();
            cy.focused().type('{rightarrow}');

            cy.get(screen).contains('[role="tab"]', 'Settings').should('have.attr', 'aria-selected', 'true').and('have.focus');
            cy.get('#hr-cache-ttl').should('be.visible');
            cy.get(`${screen} table`).should('not.be.visible');
        });

        it('saves the settings, and the module and the report apply them', () => {
            const counts = countOperations();
            openScreen();
            openSettings();

            cy.get('#hr-cache-ttl').clear();
            cy.get('#hr-cache-ttl').type('120');
            cy.get('#hr-health-RED').check();
            cy.get('#hr-risky-modules').clear();
            cy.get('#hr-check-KarafSshConsole').uncheck();
            cy.contains(`${screen} button`, 'Save the settings').click();

            cy.contains(`${screen} output`, 'The settings are saved, and the module applies them.', {timeout: 60000}).should('be.visible');
            cy.then(() => {
                expect(counts.HardeningReportSaveSettings, 'the save requests').to.eq(1);
            });
            cy.contains(`${screen} button`, 'Save the settings').should('have.focus');
            readSettings().then(settings => {
                expect(settings.cacheTtl).to.eq(120);
                expect(settings.maxHealth).to.eq('RED');
                expect(settings.riskyModules).to.deep.equal([]);
                expect(settings.disabledChecks).to.deep.equal(['KarafSshConsole']);
            });

            // The report tab reads the report again after a save.
            cy.get(screen).contains('[role="tab"]', 'Report').click();
            cy.get(`${screen} table tbody tr`, {timeout: 60000}).should('have.length', CHECK_IDS.length - 1);
            cy.contains(`${screen} p`, 'The settings leave these checks out:').should('contain.text', 'KarafSshConsole');
            cy.screenshot('hardening-report-after-save', {capture: 'fullPage'});

            // The settings come from Jahia, not from the page: a new page shows the same values.
            cy.reload();
            cy.get(screen, {timeout: 60000}).should('be.visible');
            openSettings();
            cy.get('#hr-cache-ttl').should('have.value', '120');
            cy.get('#hr-health-RED').should('be.checked');
            cy.get('#hr-risky-modules').should('have.value', '');
            cy.get('#hr-check-KarafSshConsole').should('not.be.checked');
        });

        it('refuses a value that is not valid, and sends no save', () => {
            const counts = countOperations();
            openScreen();
            openSettings();

            cy.get('#hr-cache-ttl').clear();
            cy.get('#hr-cache-ttl').type('soon');
            cy.contains(`${screen} button`, 'Save the settings').click();

            cy.get('#hr-cache-ttl').should('have.attr', 'aria-invalid', 'true').and('have.focus');
            cy.contains(`${screen} [role="alert"]`, 'The settings were not saved').should('be.visible');
            cy.screenshot('hardening-settings-error', {capture: 'fullPage'});
            cy.then(() => {
                // The count of the settings request proves that the counter sees the requests of the screen.
                expect(counts.HardeningReportSettings, 'the requests of the settings').to.eq(1);
                expect(counts.HardeningReportSaveSettings, 'the save requests').to.eq(undefined);
            });
        });
    });

    describe('the access', () => {
        it('serves the texts of the screen in English and in French', () => {
            ['en', 'fr'].forEach(language => {
                cy.request(`/modules/hardening-report/javascript/locales/${language}.json`).then(response => {
                    expect(response.status).to.eq(200);
                    expect(response.body.label.menuEntry, `the menu entry in ${language}`).to.be.a('string').that.is.not.empty;
                });
            });
        });

        it('does not show the screen to an editor of a site', () => {
            cy.login(editor.username, editor.password);
            cy.visit(screenUrl, {failOnStatusCode: false});

            // The main navigation proves that the editor is signed in and that Jahia loaded its extensions.
            cy.get('.moonstone-primaryNav', {timeout: 60000}).should('be.visible');
            // A screen would need a moment to read its data: as root, it shows in less time than this.
            // eslint-disable-next-line cypress/no-unnecessary-waiting
            cy.wait(5000);
            cy.get(screen).should('not.exist');
            cy.get('body').should('not.contain.text', 'Hardening report');
            cy.screenshot('hardening-editor', {capture: 'fullPage'});
        });
    });
});
