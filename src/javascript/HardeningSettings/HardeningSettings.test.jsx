import React from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';
import {fireEvent, render, screen, waitFor, within} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import axe from 'axe-core';
import {useMutation, useQuery} from '@apollo/client';
import {HardeningSettings} from './HardeningSettings';
import {readAppliedOnce, saveSettings} from './saveSettings';
import {PID} from './settingsModel';

vi.mock('@apollo/client', () => ({
    gql: strings => strings.join(''),
    useQuery: vi.fn(),
    useMutation: vi.fn()
}));
vi.mock('./saveSettings', () => ({saveSettings: vi.fn(), readAppliedOnce: vi.fn()}));

const settings = {
    cacheTtl: 300,
    maxHealth: 'YELLOW',
    riskyModules: ['extended-groovy-console', 'osgi-configurations-manager'],
    disabledChecks: ['KarafSshConsole'],
    unknownCheckIds: [],
    checks: [
        {id: 'OperatingMode', severity: 'HIGH', description: 'Jahia runs in production mode.', enabled: true},
        {id: 'KarafSshConsole', severity: 'MEDIUM', description: 'The SSH console of Karaf is closed.', enabled: false},
        {id: 'RiskyModules', severity: 'HIGH', description: 'No risky module is started.', enabled: true}
    ]
};

const answer = value => ({admin: {jahia: {hardeningReport: {settings: value}}}});
const mutate = vi.fn();
const refetch = vi.fn();

const onSaved = vi.fn();

const show = (query = {data: answer(settings), loading: false}) => {
    useQuery.mockReturnValue({refetch, ...query});
    useMutation.mockReturnValue([mutate]);
    return render(<HardeningSettings onSaved={onSaved}/>);
};

// The contrast rule needs a layout, which jsdom does not compute. The Cypress suite runs it in a browser.
const violations = async container => {
    const results = await axe.run(container, {rules: {'color-contrast': {enabled: false}}});
    return results.violations.map(violation => `${violation.id}: ${violation.nodes.map(node => node.html).join(' ')}`);
};

const cacheField = () => screen.getByLabelText('Cache duration, in seconds');
const modulesField = () => screen.getByLabelText('Modules that a production server must not run');
const saveButton = () => screen.getByRole('button', {name: 'Save the settings'});
const discardButton = () => screen.getByRole('button', {name: 'Discard the changes'});
const readAgainButton = () => screen.getByRole('button', {name: 'Read the settings again'});
// A button that is not available keeps the keyboard focus: it has aria-disabled, and it is not disabled.
const expectUnavailable = button => {
    expect(button).toHaveAttribute('aria-disabled', 'true');
    expect(button).toBeEnabled();
};

const expectAvailable = button => expect(button).not.toHaveAttribute('aria-disabled');
const pendingSave = () => {
    let finish;
    saveSettings.mockReturnValue(new Promise(resolve => {
        finish = resolve;
    }));
    return result => finish(result);
};

describe('HardeningSettings', () => {
    beforeEach(() => {
        saveSettings.mockReset();
    });

    describe('before the settings are read', () => {
        it('says that the settings load', () => {
            show({data: undefined, loading: true});

            expect(screen.getByRole('status')).toHaveTextContent('Loading the settings.');
            expect(screen.queryByRole('form')).not.toBeInTheDocument();
        });

        it('says that the settings could not be read, and reads them again on request', async () => {
            let finish;
            refetch.mockReturnValue(new Promise(resolve => {
                finish = resolve;
            }));
            show({data: undefined, loading: false, error: new Error('refused')});

            expect(screen.getByRole('alert')).toHaveTextContent('The settings could not be read.');
            await userEvent.click(screen.getByRole('button', {name: 'Read the settings again'}));

            expect(refetch).toHaveBeenCalledTimes(1);
            expect(screen.getByRole('status')).toHaveTextContent('Loading the settings.');
            finish({});
            expect(await screen.findByRole('alert')).toHaveTextContent('The settings could not be read.');
        });

        it('says again that the settings could not be read when the new reading fails', async () => {
            const logged = vi.spyOn(console, 'error').mockImplementation(() => {});
            refetch.mockRejectedValue(new Error('network'));
            show({data: undefined, loading: false, error: new Error('refused')});

            await userEvent.click(screen.getByRole('button', {name: 'Read the settings again'}));

            expect(await screen.findByRole('alert')).toHaveTextContent('The settings could not be read.');
            expect(logged).toHaveBeenCalled();
            logged.mockRestore();
        });

        it('says that the settings could not be read when the answer holds none', () => {
            show({data: {admin: {jahia: {hardeningReport: null}}}, loading: false});

            expect(screen.getByRole('alert')).toHaveTextContent('The settings could not be read.');
        });

        // The screen has two queries on the same field. With the cache, each answer could remove the other one.
        it('reads the settings from Jahia each time, and keeps them out of the cache of the page', () => {
            show();

            expect(useQuery).toHaveBeenCalledWith(expect.anything(), expect.objectContaining({fetchPolicy: 'no-cache'}));
            expect(useMutation).toHaveBeenCalledWith(expect.anything(), expect.objectContaining({fetchPolicy: 'no-cache'}));
        });
    });

    describe('the form', () => {
        it('shows each setting in its field', () => {
            show();

            expect(cacheField()).toHaveValue('300');
            expect(screen.getByRole('radio', {name: 'YELLOW (default)'})).toBeChecked();
            expect(screen.getByRole('radio', {name: 'GREEN'})).not.toBeChecked();
            expect(screen.getByRole('radio', {name: 'RED'})).not.toBeChecked();
            expect(modulesField()).toHaveValue('extended-groovy-console\nosgi-configurations-manager');
            expect(screen.getByRole('checkbox', {name: 'OperatingMode'})).toBeChecked();
            expect(screen.getByRole('checkbox', {name: 'KarafSshConsole'})).not.toBeChecked();
            expect(screen.getByText('Checks that run: 2 of 3.')).toBeInTheDocument();
        });

        it('has one heading for each group of settings', () => {
            show();

            expect(screen.getAllByRole('heading', {level: 2}).map(heading => heading.textContent))
                .toEqual(['Report cache', 'Highest probe health', 'Risky modules', 'Checks']);
        });

        it('names the form, the group of radio buttons and the group of checks', () => {
            show();

            expect(screen.getByRole('form', {name: 'Settings of the hardening report'})).toBeInTheDocument();
            expect(screen.getByRole('radiogroup', {name: 'Highest probe health'})).toBeInTheDocument();
            expect(screen.getByRole('group', {name: 'Checks'})).toBeInTheDocument();
        });

        it('describes each check with its severity and with what it verifies, in English', () => {
            show();

            const checkbox = screen.getByRole('checkbox', {name: 'KarafSshConsole'});
            expect(checkbox).toHaveAccessibleDescription('Severity: medium. The SSH console of Karaf is closed.');
            expect(screen.getByText('The SSH console of Karaf is closed.')).toHaveAttribute('lang', 'en');
        });

        it('warns about RED only when RED is selected', async () => {
            show();
            expect(screen.queryByText(/a load balancer that reads the health check/)).not.toBeInTheDocument();

            await userEvent.click(screen.getByRole('radio', {name: 'RED'}));

            expect(screen.getByText(/a load balancer that reads the health check/)).toBeInTheDocument();
            expect(screen.getByRole('radio', {name: 'RED'})).toBeChecked();
        });

        it('gives the warning about RED as a description of the RED option', async () => {
            show();
            expect(screen.getByRole('radio', {name: 'RED'})).not.toHaveAccessibleDescription(/a load balancer/);

            await userEvent.click(screen.getByRole('radio', {name: 'RED'}));

            expect(screen.getByRole('radio', {name: 'RED'})).toHaveAccessibleDescription(/a load balancer that reads the health check/);
        });

        it('counts the checks that are left out, and warns about them', async () => {
            show();
            expect(screen.getByText(/Checks left out: 1\./)).toBeInTheDocument();

            await userEvent.click(screen.getByRole('checkbox', {name: 'KarafSshConsole'}));

            expect(screen.getByText('Checks that run: 3 of 3.')).toBeInTheDocument();
            expect(screen.queryByText(/Checks left out/)).not.toBeInTheDocument();
        });

        it('names the ids of the configuration that are no check ids', () => {
            show({data: answer({...settings, unknownCheckIds: ['NoSuchCheck', '<b>bold</b>']}), loading: false});

            const notice = screen.getByText(/ids that are no check ids/).closest('p');
            expect(notice).toHaveTextContent('NoSuchCheck, <b>bold</b>');
            expect(notice.querySelector('b')).toBeNull();
        });

        it('shows no notice about unknown ids when the configuration has none', () => {
            show();

            expect(screen.queryByText(/ids that are no check ids/)).not.toBeInTheDocument();
        });

        it('has no accessibility violation that axe detects', async () => {
            const {container} = show({data: answer({...settings, unknownCheckIds: ['NoSuchCheck']}), loading: false});
            await userEvent.click(screen.getByRole('radio', {name: 'RED'}));

            expect(await violations(container)).toEqual([]);
        });
    });

    describe('a save', () => {
        it('stores the values of the form and says that the module applies them', async () => {
            const applied = {...settings, cacheTtl: 60, maxHealth: 'RED', disabledChecks: [], checks: settings.checks.map(check => ({...check, enabled: true}))};
            saveSettings.mockResolvedValue({applied: true, settings: applied});
            show();
            await userEvent.clear(cacheField());
            await userEvent.type(cacheField(), '60');
            await userEvent.click(screen.getByRole('radio', {name: 'RED'}));
            await userEvent.click(screen.getByRole('checkbox', {name: 'KarafSshConsole'}));

            await userEvent.click(saveButton());

            expect(saveSettings).toHaveBeenCalledExactlyOnceWith({
                mutate,
                refetch,
                variables: {
                    pid: PID,
                    cacheTtl: '60',
                    maxHealth: 'RED',
                    riskyModules: 'extended-groovy-console,osgi-configurations-manager',
                    disabledChecks: ''
                }
            });
            expect(await screen.findByText('The settings are saved, and the module applies them.')).toBeInTheDocument();
            expect(screen.getByRole('status')).toHaveTextContent('The settings are saved, and the module applies them.');
            expectUnavailable(discardButton());
            expect(saveButton()).toHaveFocus();
            expect(onSaved).toHaveBeenCalledTimes(1);
        });

        it('says that the save runs, and takes no second save in that time', async () => {
            const finish = pendingSave();
            show();

            await userEvent.click(saveButton());

            expect(screen.getByRole('status')).toHaveTextContent('Saving the settings.');
            expect(screen.getByRole('form')).toHaveAttribute('aria-busy', 'true');
            expectUnavailable(saveButton());
            await userEvent.click(saveButton());
            await userEvent.type(modulesField(), '{Control>}{Enter}{/Control}');
            await userEvent.type(cacheField(), '{Enter}');
            // A script or a browser extension can submit the form without the button.
            fireEvent.submit(screen.getByRole('form'));
            expect(saveSettings).toHaveBeenCalledTimes(1);
            finish({applied: true, settings});
            await waitFor(() => expectAvailable(saveButton()));
            expect(screen.getByRole('form')).toHaveAttribute('aria-busy', 'false');
        });

        it('takes no change of a field while the save runs, so that the answer loses no change', async () => {
            const finish = pendingSave();
            show();
            await userEvent.click(saveButton());

            await userEvent.type(cacheField(), '9');
            await userEvent.click(screen.getByRole('radio', {name: 'RED'}));
            await userEvent.click(screen.getByRole('checkbox', {name: 'OperatingMode'}));

            expect(cacheField()).toHaveValue('300');
            expect(cacheField()).toHaveAttribute('aria-disabled', 'true');
            expect(screen.getByRole('radio', {name: 'YELLOW (default)'})).toBeChecked();
            expect(screen.getByRole('checkbox', {name: 'OperatingMode'})).toBeChecked();
            expect(screen.getByRole('status')).toHaveTextContent('Saving the settings.');
            expectUnavailable(discardButton());
            finish({applied: true, settings});
            expect(await screen.findByText('The settings are saved, and the module applies them.')).toBeInTheDocument();
            expect(cacheField()).not.toHaveAttribute('aria-disabled');
        });

        describe('that the node does not apply in time', () => {
            const applied = {...settings, cacheTtl: 60};
            const saveWithoutEffect = async () => {
                saveSettings.mockResolvedValue({applied: false, settings});
                show();
                await userEvent.clear(cacheField());
                await userEvent.type(cacheField(), '60');
                await userEvent.click(saveButton());
                await screen.findByText(/this node does not apply them yet/);
            };

            it('says so, and reads the report again', async () => {
                await saveWithoutEffect();

                expect(screen.getByRole('status')).toHaveTextContent(/this node does not apply them yet/);
                expect(onSaved).toHaveBeenCalledTimes(1);
            });

            it('keeps the stored values in the form, and offers no return to the earlier values', async () => {
                await saveWithoutEffect();

                expect(cacheField()).toHaveValue('60');
                expectUnavailable(discardButton());
            });

            it('discards a later change back to the stored values', async () => {
                await saveWithoutEffect();
                await userEvent.clear(cacheField());
                await userEvent.type(cacheField(), '5');

                await userEvent.click(discardButton());

                expect(cacheField()).toHaveValue('60');
            });

            it('reads the settings again on request, and says when the module applies them', async () => {
                await saveWithoutEffect();
                readAppliedOnce.mockResolvedValue({applied: true, settings: applied});

                await userEvent.click(readAgainButton());

                expect(readAppliedOnce).toHaveBeenCalledExactlyOnceWith({refetch, variables: expect.objectContaining({cacheTtl: '60'})});
                expect(await screen.findByText('The settings are saved, and the module applies them.')).toBeInTheDocument();
                expect(screen.queryByRole('button', {name: 'Read the settings again'})).not.toBeInTheDocument();
                expect(saveButton()).toHaveFocus();
                expect(onSaved).toHaveBeenCalledTimes(2);
            });

            it('says that the module still does not apply the settings after a new reading', async () => {
                await saveWithoutEffect();
                let finish;
                readAppliedOnce.mockReturnValue(new Promise(resolve => {
                    finish = resolve;
                }));

                await userEvent.click(readAgainButton());

                expect(screen.getByRole('status')).toHaveTextContent('Reading the settings.');
                expectUnavailable(readAgainButton());
                finish({applied: false, settings});
                expect(await screen.findByText(/this node does not apply them yet/)).toBeInTheDocument();
                expect(readAgainButton()).toHaveFocus();
                expect(onSaved).toHaveBeenCalledTimes(1);
            });

            it('offers no new reading once the form changes', async () => {
                await saveWithoutEffect();

                await userEvent.type(cacheField(), '0');

                expect(screen.queryByRole('button', {name: 'Read the settings again'})).not.toBeInTheDocument();
            });
        });

        it('works without a function to call after a save', async () => {
            saveSettings.mockResolvedValue({applied: true, settings});
            useQuery.mockReturnValue({refetch, data: answer(settings), loading: false});
            useMutation.mockReturnValue([mutate]);
            render(<HardeningSettings/>);

            await userEvent.click(saveButton());

            expect(await screen.findByText('The settings are saved, and the module applies them.')).toBeInTheDocument();
        });

        it('says that the save failed, and keeps the values of the form', async () => {
            const logged = vi.spyOn(console, 'error').mockImplementation(() => {});
            saveSettings.mockRejectedValue(new Error('refused'));
            show();
            await userEvent.clear(cacheField());
            await userEvent.type(cacheField(), '60');

            await userEvent.click(saveButton());

            expect(await screen.findByRole('alert')).toHaveTextContent('The settings were not saved. Jahia refused the change or did not answer.');
            expect(cacheField()).toHaveValue('60');
            expect(logged).toHaveBeenCalled();
            expect(onSaved).not.toHaveBeenCalled();
            logged.mockRestore();
        });

        it('stores nothing when a field is invalid, and moves to the first invalid field', async () => {
            show();
            await userEvent.clear(cacheField());
            await userEvent.type(cacheField(), 'soon');
            await userEvent.type(modulesField(), '\nbad name');

            await userEvent.click(saveButton());

            expect(saveSettings).not.toHaveBeenCalled();
            expect(screen.getByRole('alert')).toHaveTextContent('Correct each field that shows an error.');
            expect(cacheField()).toHaveFocus();
            expect(cacheField()).toBeInvalid();
            expect(cacheField()).toHaveAccessibleDescription(expect.stringContaining('Error: Write a whole number of seconds'));
            expect(modulesField()).toBeInvalid();
            expect(modulesField()).toHaveAccessibleDescription(expect.stringContaining('Error: A symbolic name holds only'));
        });

        it('moves to the list of modules when it is the only invalid field', async () => {
            show();
            await userEvent.type(modulesField(), '\nbad name');

            await userEvent.click(saveButton());

            expect(modulesField()).toHaveFocus();
            expect(cacheField()).toBeValid();
        });

        it('removes the error of a field once its value is valid', async () => {
            show();
            await userEvent.clear(cacheField());
            await userEvent.click(saveButton());
            expect(cacheField()).toBeInvalid();

            await userEvent.type(cacheField(), '10');

            expect(cacheField()).toBeValid();
            expect(screen.queryByText(/Write a whole number of seconds/)).not.toBeInTheDocument();
        });

        it('has no accessibility violation that axe detects when fields are invalid', async () => {
            const {container} = show();
            await userEvent.clear(cacheField());
            await userEvent.type(modulesField(), '\nbad name');
            await userEvent.click(saveButton());

            expect(await violations(container)).toEqual([]);
        });

        it('saves with the Enter key in a text field', async () => {
            saveSettings.mockResolvedValue({applied: true, settings});
            show();

            await userEvent.type(cacheField(), '{Enter}');

            expect(saveSettings).toHaveBeenCalledTimes(1);
        });
    });

    describe('a discard', () => {
        it('is possible only when the form holds a change', async () => {
            show();
            expect(discardButton()).toHaveAttribute('aria-disabled', 'true');

            await userEvent.click(screen.getByRole('checkbox', {name: 'OperatingMode'}));

            expect(discardButton()).not.toHaveAttribute('aria-disabled');
        });

        it('puts the applied settings back, and removes the errors', async () => {
            show();
            await userEvent.clear(cacheField());
            await userEvent.click(screen.getByRole('radio', {name: 'GREEN'}));
            await userEvent.click(screen.getByRole('checkbox', {name: 'OperatingMode'}));
            await userEvent.click(saveButton());
            expect(cacheField()).toBeInvalid();

            await userEvent.click(discardButton());

            expect(cacheField()).toHaveValue('300');
            expect(cacheField()).toBeValid();
            expect(screen.getByRole('radio', {name: 'YELLOW (default)'})).toBeChecked();
            expect(screen.getByRole('checkbox', {name: 'OperatingMode'})).toBeChecked();
            expect(within(screen.getByRole('form')).queryByRole('alert')).toBeEmptyDOMElement();
        });

        it('keeps the keyboard focus on its button', async () => {
            show();
            await userEvent.click(screen.getByRole('checkbox', {name: 'OperatingMode'}));

            await userEvent.click(discardButton());

            expectUnavailable(discardButton());
            expect(discardButton()).toHaveFocus();
        });

        it('does nothing when the form holds no change', async () => {
            saveSettings.mockResolvedValue({applied: true, settings});
            show();
            await userEvent.click(saveButton());
            await screen.findByText('The settings are saved, and the module applies them.');
            expectUnavailable(discardButton());

            await userEvent.click(discardButton());

            expect(screen.getByRole('status')).toHaveTextContent('The settings are saved, and the module applies them.');
        });
    });
});
