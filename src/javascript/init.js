import {registry} from '@jahia/ui-extender';
import i18next from 'i18next';
import {register} from './HardeningReport/register';

/** The app-shell calls this function when it loads the module. */
export default function init() {
    registry.add('callback', 'hardening-report', {
        targets: ['jahiaApp-init:50'],
        callback: async () => {
            // The label of the menu entry and the texts of the screen are in this namespace.
            await i18next.loadNamespaces('hardening-report');
            register();
        }
    });
}
