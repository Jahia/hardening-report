import React, {useState} from 'react';
import {describe, expect, it} from 'vitest';
import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {panelId, tabId, Tabs} from './Tabs';

const tabs = [{id: 'one', label: 'One'}, {id: 'two', label: 'Two'}, {id: 'three', label: 'Three'}];

const Example = ({first = 'one'}) => {
    const [selected, setSelected] = useState(first);
    return <Tabs label="Views" tabs={tabs} selected={selected} onSelect={setSelected}/>;
};

const tab = name => screen.getByRole('tab', {name});
const selectedTab = () => screen.getByRole('tab', {selected: true});

describe('Tabs', () => {
    it('names the list, and selects one tab', () => {
        render(<Example/>);

        expect(screen.getByRole('tablist', {name: 'Views'})).toBeInTheDocument();
        expect(selectedTab()).toHaveTextContent('One');
    });

    it('gives each tab the id that its panel names', () => {
        render(<Example/>);

        expect(tab('Two')).toHaveAttribute('id', tabId('two'));
        expect(tab('Two')).toHaveAttribute('aria-controls', panelId('two'));
    });

    it('lets the Tab key reach only the selected tab', () => {
        render(<Example first="two"/>);

        expect(tabs.map(({label}) => tab(label).tabIndex)).toEqual([-1, 0, -1]);
    });

    it('selects a tab on a click', async () => {
        render(<Example/>);

        await userEvent.click(tab('Three'));

        expect(selectedTab()).toHaveTextContent('Three');
    });

    it.each([
        ['{ArrowRight}', 'one', 'Two'],
        ['{ArrowRight}', 'three', 'One'],
        ['{ArrowLeft}', 'one', 'Three'],
        ['{ArrowLeft}', 'two', 'One'],
        ['{Home}', 'three', 'One'],
        ['{End}', 'one', 'Three']
    ])('with %s on the tab "%s", selects the tab "%s" and moves there', async (key, first, expected) => {
        render(<Example first={first}/>);
        selectedTab().focus();

        await userEvent.keyboard(key);

        expect(selectedTab()).toHaveTextContent(expected);
        expect(tab(expected)).toHaveFocus();
    });

    it.each(['Alt', 'Control', 'Meta'])('leaves the arrow keys with the %s key to the browser', async modifier => {
        render(<Example first="two"/>);
        selectedTab().focus();

        await userEvent.keyboard(`{${modifier}>}{ArrowLeft}{/${modifier}}`);

        expect(selectedTab()).toHaveTextContent('Two');
    });

    it('keeps the selected tab on another key', async () => {
        render(<Example/>);
        selectedTab().focus();

        await userEvent.keyboard('a');

        expect(selectedTab()).toHaveTextContent('One');
    });
});
