import React from 'react';
import {describe, expect, it, vi} from 'vitest';
import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {ActionButton} from './ActionButton';

describe('ActionButton', () => {
    it('runs its action on a click', async () => {
        const action = vi.fn();
        render(<ActionButton label="Go" onClick={action}/>);

        await userEvent.click(screen.getByRole('button', {name: 'Go'}));

        expect(action).toHaveBeenCalledTimes(1);
        expect(screen.getByRole('button', {name: 'Go'})).not.toHaveAttribute('aria-disabled');
    });

    it('does nothing when it is not available, and can still take the keyboard focus', async () => {
        const action = vi.fn();
        const submit = vi.fn(event => event.preventDefault());
        render(<form onSubmit={submit}><ActionButton isUnavailable type="submit" label="Go" onClick={action}/></form>);

        await userEvent.click(screen.getByRole('button', {name: 'Go'}));

        expect(action).not.toHaveBeenCalled();
        expect(submit).not.toHaveBeenCalled();
        expect(screen.getByRole('button', {name: 'Go'})).toHaveAttribute('aria-disabled', 'true');
        expect(screen.getByRole('button', {name: 'Go'})).toHaveFocus();
    });

    it('submits its form without an action of its own', async () => {
        const submit = vi.fn(event => event.preventDefault());
        render(<form onSubmit={submit}><ActionButton type="submit" label="Go"/></form>);

        await userEvent.click(screen.getByRole('button', {name: 'Go'}));

        expect(submit).toHaveBeenCalledTimes(1);
    });

    it('has the colours of the screen for the main button and for the outlined button', () => {
        render(<><ActionButton color="accent" label="Main"/><ActionButton variant="outlined" label="Other"/></>);

        expect(screen.getByRole('button', {name: 'Main'}).className).toMatch(/actionAccent/);
        expect(screen.getByRole('button', {name: 'Main'}).className).not.toMatch(/actionOutlined|unavailable/);
        expect(screen.getByRole('button', {name: 'Other'}).className).toMatch(/actionOutlined/);
    });
});
