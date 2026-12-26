import {beforeEach, describe, expect, it, vi} from 'vitest';
import {render, screen} from '@testing-library/react';
import {registry} from '@jahia/ui-extender';
import i18next from 'i18next';
import init from './init';

vi.mock('@jahia/ui-extender', () => ({registry: {add: vi.fn()}}));
vi.mock('i18next', () => ({default: {loadNamespaces: vi.fn(() => Promise.resolve())}}));
vi.mock('./HardeningReport/HardeningReportAdmin', () => ({HardeningReportAdmin: () => 'the screen of the module'}));

const added = type => registry.add.mock.calls.filter(call => call[0] === type);

describe('init', () => {
    beforeEach(() => {
        registry.add.mockClear();
    });

    it('adds one callback, which runs when the Jahia application starts', () => {
        init();

        expect(registry.add).toHaveBeenCalledTimes(1);
        const [type, key, callback] = registry.add.mock.calls[0];
        expect([type, key]).toEqual(['callback', 'hardening-report']);
        expect(callback.targets).toEqual(['jahiaApp-init:50']);
    });

    it('adds no screen before the callback runs', () => {
        init();

        expect(added('adminRoute')).toEqual([]);
    });

    it('loads the texts of the module, then adds the screen to the server administration', async () => {
        init();
        await registry.add.mock.calls[0][2].callback();

        expect(i18next.loadNamespaces).toHaveBeenCalledExactlyOnceWith('hardening-report');
        expect(added('adminRoute')).toHaveLength(1);
        const [, key, route] = added('adminRoute')[0];
        expect(key).toBe('hardeningReport');
        expect(route).toMatchObject({
            targets: ['administration-server-configuration:30'],
            requiredPermission: 'admin',
            label: 'hardening-report:label.menuEntry',
            isSelectable: true
        });
    });

    it('renders the screen of the module for the route', async () => {
        init();
        await registry.add.mock.calls[0][2].callback();
        const [, , route] = added('adminRoute')[0];

        render(route.render());

        expect(screen.getByText('the screen of the module')).toBeInTheDocument();
    });
});
