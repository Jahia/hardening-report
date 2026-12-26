import React from 'react';
import {describe, expect, it, vi} from 'vitest';
import {render, screen, waitFor, within} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import axe from 'axe-core';
import {useQuery} from '@apollo/client';
import {ReportPanel} from './ReportPanel';

vi.mock('@apollo/client', () => ({
    gql: strings => strings.join(''),
    useQuery: vi.fn()
}));

const checks = [
    {id: 'OperatingMode', severity: 'HIGH', status: 'PASS', description: 'Jahia runs in production mode.', message: 'The mode is production.', remediation: ''},
    {id: 'CorsOrigins', severity: 'HIGH', status: 'FAIL', description: 'CORS allows no wildcard.', message: 'The origins hold <b>*</b>.', remediation: 'Name each origin.'},
    {id: 'ApiTokenExpiry', severity: 'MEDIUM', status: 'WARN', description: 'Tokens expire.', message: '2 tokens never expire.', remediation: 'Set an expiry date.'}
];

const report = {
    checkedAt: '2026-12-23T10:00:00Z',
    checks,
    settings: {checks: [...checks.map(check => ({id: check.id, enabled: true})), {id: 'KarafSshConsole', enabled: false}]}
};

const answer = value => ({admin: {jahia: {hardeningReport: value}}});
const refetch = vi.fn();

const show = (query = {data: answer(report), loading: false}) => {
    useQuery.mockReturnValue({refetch, ...query});
    return render(<ReportPanel/>);
};

// The contrast rule needs a layout, which jsdom does not compute. The Cypress suite runs it in a browser.
const violations = async container => {
    const results = await axe.run(container, {rules: {'color-contrast': {enabled: false}}});
    return results.violations.map(violation => `${violation.id}: ${violation.nodes.map(node => node.html).join(' ')}`);
};

const runButton = () => screen.getByRole('button', {name: 'Run the checks now'});
const row = id => screen.getByRole('rowheader', {name: new RegExp(`^${id}`)}).closest('tr');

describe('ReportPanel', () => {
    describe('before the report is read', () => {
        it('says that the report loads', () => {
            show({data: undefined, loading: true});

            expect(screen.getByRole('status')).toHaveTextContent('Loading the report.');
            expect(screen.queryByRole('table')).not.toBeInTheDocument();
        });

        it('says that the report could not be read, and reads it again on request without a new run', async () => {
            let finish;
            refetch.mockReturnValue(new Promise(resolve => {
                finish = resolve;
            }));
            show({data: undefined, loading: false, error: new Error('refused')});

            expect(screen.getByRole('alert')).toHaveTextContent('The report could not be read.');
            await userEvent.click(screen.getByRole('button', {name: 'Read the report again'}));

            expect(refetch).toHaveBeenCalledExactlyOnceWith({refresh: false});
            expect(screen.getByRole('status')).toHaveTextContent('Loading the report.');
            finish({});
            expect(await screen.findByRole('alert')).toHaveTextContent('The report could not be read.');
        });

        it('says again that the report could not be read when the new reading fails', async () => {
            const logged = vi.spyOn(console, 'error').mockImplementation(() => {});
            refetch.mockRejectedValue(new Error('network'));
            show({data: undefined, loading: false, error: new Error('refused')});

            await userEvent.click(screen.getByRole('button', {name: 'Read the report again'}));

            expect(await screen.findByRole('alert')).toHaveTextContent('The report could not be read.');
            expect(logged).toHaveBeenCalled();
            logged.mockRestore();
        });

        it('says that the report could not be read when the answer holds no list of checks', () => {
            show({data: answer({checkedAt: '2026-12-23T10:00:00Z', checks: null}), loading: false});

            expect(screen.getByRole('alert')).toHaveTextContent('The report could not be read.');
        });

        // The screen has two queries on the same field. With the cache, each answer could remove the other one.
        it('asks Jahia for the last report each time, and keeps it out of the cache of the page', () => {
            show();

            expect(useQuery).toHaveBeenCalledWith(expect.anything(), {variables: {refresh: false}, fetchPolicy: 'no-cache'});
        });
    });

    describe('the global status', () => {
        const globalText = () => screen.getByRole('heading', {name: 'Global status'}).closest('section');

        it('is the worst status of the checks, with its meaning', () => {
            show();

            expect(within(globalText()).getByText('At least one check fails.').closest('p')).toHaveTextContent(/FAIL/);
        });

        it.each([
            ['PASS', 'Every check passes.'],
            ['UNKNOWN', 'No check found a problem, but at least one check cannot tell on this Jahia.'],
            ['ERROR', 'No check found a problem, but at least one check failed to run.'],
            ['WARN', 'At least one check warns, and no check fails.']
        ])('says what the global status %s means', (status, meaning) => {
            show({data: answer({...report, checks: [{...checks[0], status}]}), loading: false});

            expect(within(globalText()).getByText(meaning)).toBeInTheDocument();
        });

        it('says that no check runs when the report is empty', () => {
            show({data: answer({...report, checks: []}), loading: false});

            expect(within(globalText()).getByText('No check runs, because the settings leave every check out.')).toBeInTheDocument();
        });

        it('counts the checks of each status, the worst status first', () => {
            show();

            const counts = within(screen.getByRole('list', {name: 'Number of checks for each status'})).getAllByRole('listitem');
            expect(counts.map(item => item.textContent.replace(/[^A-Z0-9 ]/g, '').trim()))
                .toEqual(['FAIL 1', 'WARN 1', 'ERROR 0', 'UNKNOWN 0', 'PASS 1']);
        });

        it('gives the time of the checks in a form that a program can read', () => {
            show();

            const time = within(globalText()).getByText(/2026/);
            expect(time.tagName).toBe('TIME');
            expect(time).toHaveAttribute('datetime', '2026-12-23T10:00:00Z');
        });

        it('names the checks that the settings leave out', () => {
            show();

            expect(screen.getByText('The settings leave these checks out:').closest('p')).toHaveTextContent('KarafSshConsole');
        });

        it('says nothing about checks left out when every check runs', () => {
            show({data: answer({...report, settings: {checks: [{id: 'OperatingMode', enabled: true}]}}), loading: false});

            expect(screen.queryByText('The settings leave these checks out:')).not.toBeInTheDocument();
        });
    });

    describe('the table of the checks', () => {
        it('has one row for each check, in the order of the report', () => {
            show();

            expect(screen.getAllByRole('rowheader').map(header => header.querySelector('span').textContent))
                .toEqual(['OperatingMode', 'CorsOrigins', 'ApiTokenExpiry']);
        });

        it('names its columns', () => {
            show();

            expect(screen.getAllByRole('columnheader').map(header => header.textContent))
                .toEqual(['Check', 'Severity', 'Status', 'What the check saw', 'Fix']);
            expect(screen.getByRole('table', {name: 'Result of each check'})).toBeInTheDocument();
        });

        it('gives the severity, the status, the message and the fix of a check', () => {
            show();

            const cells = within(row('CorsOrigins')).getAllByRole('cell');
            expect(cells.map(cell => cell.textContent.replace(/^[^A-Za-z0-9]+/, '')))
                .toEqual(['high', 'FAIL', 'The origins hold <b>*</b>.', 'Name each origin.']);
        });

        it('shows the text of the module as text, never as markup', () => {
            show();

            expect(row('CorsOrigins').querySelector('b')).toBeNull();
        });

        it('marks the texts that the module gives as English', () => {
            show();

            expect(screen.getByText('CORS allows no wildcard.')).toHaveAttribute('lang', 'en');
            expect(screen.getByText('The origins hold <b>*</b>.')).toHaveAttribute('lang', 'en');
            expect(screen.getByText('Name each origin.')).toHaveAttribute('lang', 'en');
        });

        it('says that a check with no fix needs no action', () => {
            show();

            expect(within(row('OperatingMode')).getByText('No action')).not.toHaveAttribute('lang');
        });

        it('shows a status that it does not know as UNKNOWN', () => {
            show({data: answer({...report, checks: [{...checks[0], status: 'LATER'}]}), loading: false});

            expect(within(row('OperatingMode')).getByText('UNKNOWN')).toBeInTheDocument();
        });

        it('explains each status', () => {
            show();

            const legend = screen.getByRole('heading', {name: 'Meaning of the statuses'}).closest('section');
            expect(within(legend).getAllByRole('term').map(term => term.textContent.replace(/[^A-Z]/g, '')))
                .toEqual(['FAIL', 'WARN', 'ERROR', 'UNKNOWN', 'PASS']);
            expect(within(legend).getByText('The setting is unsafe.')).toBeInTheDocument();
        });

        it('has no accessibility violation that axe detects', async () => {
            const {container} = show();

            expect(await violations(container)).toEqual([]);
        });
    });

    describe('a run of the checks', () => {
        it('asks the module for a new report, and says when the report is up to date', async () => {
            refetch.mockResolvedValue({data: answer(report)});
            show();

            await userEvent.click(runButton());

            expect(refetch).toHaveBeenCalledExactlyOnceWith({refresh: true});
            expect(await screen.findByText('The report is up to date.')).toBeInTheDocument();
            expect(screen.getByRole('status')).toHaveTextContent('The report is up to date.');
        });

        it('says that the checks run, and takes no second run in that time', async () => {
            let finish;
            refetch.mockReturnValue(new Promise(resolve => {
                finish = resolve;
            }));
            show();

            await userEvent.click(runButton());

            expect(screen.getByRole('status')).toHaveTextContent('The checks run.');
            expect(runButton()).toHaveAttribute('aria-disabled', 'true');
            await userEvent.click(runButton());
            expect(refetch).toHaveBeenCalledTimes(1);
            finish({data: answer(report)});
            await waitFor(() => expect(runButton()).not.toHaveAttribute('aria-disabled'));
            expect(runButton()).toHaveFocus();
        });

        it.each([
            ['the request fails', () => Promise.reject(new Error('network'))],
            ['the answer holds an error', () => Promise.resolve({error: new Error('refused'), data: undefined})],
            ['the answer holds no report', () => Promise.resolve({data: answer(null)})]
        ])('says that the checks did not run when %s, and keeps the last report', async (_, result) => {
            const logged = vi.spyOn(console, 'error').mockImplementation(() => {});
            refetch.mockImplementation(result);
            show();

            await userEvent.click(runButton());

            expect(await screen.findByRole('alert')).toHaveTextContent('The checks did not run.');
            expect(screen.getByRole('table')).toBeInTheDocument();
            expect(logged).toHaveBeenCalled();
            logged.mockRestore();
        });
    });
});
