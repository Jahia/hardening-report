import React, {useRef} from 'react';
import PropTypes from 'prop-types';
import styles from '../styles.module.css';

const KEYS = {
    ArrowRight: (index, count) => (index + 1) % count,
    ArrowLeft: (index, count) => (index + count - 1) % count,
    Home: () => 0,
    End: (index, count) => count - 1
};

export const tabId = id => `hr-tab-${id}`;
export const panelId = id => `hr-panel-${id}`;

/**
 * A list of tabs with the keyboard of the ARIA tabs pattern: the arrows, Home and End move to
 * another tab and select it, and the Tab key leaves the list.
 *
 * @param {{label: string, tabs: Array<{id: string, label: string}>, selected: string, onSelect: (id: string) => void}} props
 */
export const Tabs = ({label, tabs, selected, onSelect}) => {
    const buttons = useRef([]);

    const move = (event, index) => {
        const target = KEYS[event.key];
        // A key with a modifier belongs to the browser: Alt+ArrowLeft goes back in the history.
        if (!target || event.altKey || event.ctrlKey || event.metaKey) {
            return;
        }

        event.preventDefault();
        const next = target(index, tabs.length);
        onSelect(tabs[next].id);
        buttons.current[next]?.focus();
    };

    return (
        <div role="tablist" aria-label={label} className={styles.tabs}>
            {tabs.map((tab, index) => (
                <button
                    key={tab.id}
                    ref={element => {
                        buttons.current[index] = element;
                    }}
                    id={tabId(tab.id)}
                    className={styles.tab}
                    type="button"
                    role="tab"
                    aria-selected={selected === tab.id}
                    aria-controls={panelId(tab.id)}
                    tabIndex={selected === tab.id ? 0 : -1}
                    onClick={() => onSelect(tab.id)}
                    onKeyDown={event => move(event, index)}
                >
                    {tab.label}
                </button>
            ))}
        </div>
    );
};

Tabs.propTypes = {
    label: PropTypes.string.isRequired,
    tabs: PropTypes.arrayOf(PropTypes.shape({
        id: PropTypes.string.isRequired,
        label: PropTypes.string.isRequired
    })).isRequired,
    selected: PropTypes.string.isRequired,
    onSelect: PropTypes.func.isRequired
};
