import React from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';
import {act, render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import axe from 'axe-core';
import {HardeningReportAdmin} from './HardeningReportAdmin';

const mounts = {report: 0};
let saved;

vi.mock('./ReportPanel', async () => {
    const {useEffect} = await import('react');
    return {
        ReportPanel: () => {
            useEffect(() => {
                mounts.report++;
            }, []);
            return <p>the report</p>;
        }
    };
});
vi.mock('../HardeningSettings/HardeningSettings', async () => {
    const {useState} = await import('react');
    return {
        HardeningSettings: ({onSaved}) => {
            const [value, setValue] = useState('');
            saved = onSaved;
            return <input aria-label="a setting" value={value} onChange={event => setValue(event.target.value)}/>;
        }
    };
});

const tab = name => screen.getByRole('tab', {name});
// A hidden panel has no accessible name, so the tests find a panel by the id that its tab controls.
const panel = name => document.getElementById(tab(name).getAttribute('aria-controls'));

describe('HardeningReportAdmin', () => {
    beforeEach(() => {
        mounts.report = 0;
    });

    it('has the name of the module as its only main title', () => {
        render(<HardeningReportAdmin/>);

        expect(screen.getAllByRole('heading', {level: 1}).map(heading => heading.textContent)).toEqual(['Hardening report']);
    });

    it('shows the report first', () => {
        render(<HardeningReportAdmin/>);

        expect(screen.getByRole('tablist', {name: 'Views of the hardening report'})).toBeInTheDocument();
        expect(tab('Report')).toHaveAttribute('aria-selected', 'true');
        expect(tab('Settings')).toHaveAttribute('aria-selected', 'false');
        expect(panel('Report')).toBeVisible();
        expect(panel('Settings')).not.toBeVisible();
    });

    it('shows the settings when their tab is selected', async () => {
        render(<HardeningReportAdmin/>);

        await userEvent.click(tab('Settings'));

        expect(tab('Settings')).toHaveAttribute('aria-selected', 'true');
        expect(panel('Settings')).toBeVisible();
        expect(panel('Report')).not.toBeVisible();
    });

    it('links each tab to its panel', () => {
        render(<HardeningReportAdmin/>);

        for (const name of ['Report', 'Settings']) {
            expect(panel(name)).toHaveAttribute('role', 'tabpanel');
            expect(panel(name)).toHaveAttribute('aria-labelledby', tab(name).id);
        }
    });

    it('keeps a change of the settings that is not saved when the user looks at the report', async () => {
        render(<HardeningReportAdmin/>);
        await userEvent.click(tab('Settings'));
        await userEvent.type(screen.getByLabelText('a setting'), 'not saved');

        await userEvent.click(tab('Report'));
        await userEvent.click(tab('Settings'));

        expect(screen.getByLabelText('a setting')).toHaveValue('not saved');
    });

    it('reads the report again after a save of the settings', () => {
        render(<HardeningReportAdmin/>);
        expect(mounts.report).toBe(1);

        act(() => saved());

        expect(mounts.report).toBe(2);
    });

    it('has no accessibility violation that axe detects', async () => {
        const {container} = render(<HardeningReportAdmin/>);

        const results = await axe.run(container, {rules: {'color-contrast': {enabled: false}}});

        expect(results.violations.map(violation => violation.id)).toEqual([]);
    });
});
