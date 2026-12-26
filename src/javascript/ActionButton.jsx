import React from 'react';
import {Button} from '@jahia/moonstone';
import styles from './styles.module.css';

const nothing = () => {};

/**
 * A button of the screen. A button that is not available keeps the keyboard focus: it has
 * aria-disabled and does nothing, where a disabled button would drop the focus to the top of the page.
 *
 * @param {{isUnavailable?: boolean, onClick?: (event: object) => void}} props the other props go to the Button of moonstone
 */
export const ActionButton = ({isUnavailable = false, onClick = nothing, ...props}) => (
    <Button
        size="big"
        {...props}
        className={[props.variant === 'outlined' ? styles.actionOutlined : styles.actionAccent, isUnavailable && styles.unavailable].filter(Boolean).join(' ')}
        aria-disabled={isUnavailable || undefined}
        // The Button of moonstone calls onClick in every case, so a button that submits needs one too.
        onClick={event => {
            if (isUnavailable) {
                event.preventDefault();
                return;
            }

            onClick(event);
        }}
    />
);
