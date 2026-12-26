import React from 'react';
import {registry} from '@jahia/ui-extender';
import {HardeningReportAdmin} from './HardeningReportAdmin';

/**
 * Adds the screen of the module to the server administration, under Configuration. The entry needs the
 * permission "admin": the screen reads and saves under admin.jahia in GraphQL, which needs it too.
 */
export const register = () => {
    registry.add('adminRoute', 'hardeningReport', {
        targets: ['administration-server-configuration:30'],
        requiredPermission: 'admin',
        label: 'hardening-report:label.menuEntry',
        isSelectable: true,
        render: () => <HardeningReportAdmin/>
    });
};
