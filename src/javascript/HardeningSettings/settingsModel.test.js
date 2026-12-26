import {describe, expect, it} from 'vitest';
import {
    countDisabled,
    isApplied,
    isDirty,
    MAX_CACHE_TTL,
    MAX_RISKY_MODULES,
    parseRiskyModules,
    PID,
    toForm,
    toVariables,
    validate
} from './settingsModel';

const checks = [
    {id: 'OperatingMode', severity: 'HIGH', description: 'Checks the mode.', enabled: true},
    {id: 'KarafSshConsole', severity: 'MEDIUM', description: 'Checks the console.', enabled: false},
    {id: 'RiskyModules', severity: 'HIGH', description: 'Checks the modules.', enabled: true}
];

const settings = {
    cacheTtl: 300,
    maxHealth: 'YELLOW',
    riskyModules: ['extended-groovy-console', 'osgi-configurations-manager'],
    disabledChecks: ['KarafSshConsole', 'NoSuchCheck'],
    unknownCheckIds: ['NoSuchCheck'],
    checks
};

describe('toForm', () => {
    it('gives each setting as the value of its field', () => {
        const form = toForm(settings);

        expect(form).toEqual({
            cacheTtl: '300',
            maxHealth: 'YELLOW',
            riskyModules: 'extended-groovy-console\nosgi-configurations-manager',
            enabledChecks: {OperatingMode: true, KarafSshConsole: false, RiskyModules: true}
        });
    });
});

describe('parseRiskyModules', () => {
    it('reads one name for each line or comma, without spaces and empty entries', () => {
        expect(parseRiskyModules(' a \n\nb, c ,\n')).toEqual(['a', 'b', 'c']);
    });

    it('keeps the first of two equal names', () => {
        expect(parseRiskyModules('a\nb\na')).toEqual(['a', 'b']);
    });

    it('gives no name for an empty text', () => {
        expect(parseRiskyModules('  \n ')).toEqual([]);
    });
});

describe('validate', () => {
    const valid = toForm(settings);

    it('accepts the form of valid settings', () => {
        expect(validate(valid)).toEqual({});
    });

    it('accepts a cache duration of 0 and the highest duration', () => {
        expect(validate({...valid, cacheTtl: '0'})).toEqual({});
        expect(validate({...valid, cacheTtl: ` ${MAX_CACHE_TTL} `})).toEqual({});
    });

    it.each(['', '  ', '-1', '1.5', '1e3', 'abc', '0x10', String(MAX_CACHE_TTL + 1), '99999999999'])(
        'refuses the cache duration "%s"',
        cacheTtl => {
            expect(validate({...valid, cacheTtl})).toEqual({cacheTtl: 'error.cacheTtl'});
        }
    );

    it('refuses a highest health that is not one of the three values', () => {
        expect(validate({...valid, maxHealth: 'PURPLE'})).toEqual({maxHealth: 'error.maxHealth'});
    });

    it('accepts no risky module at all', () => {
        expect(validate({...valid, riskyModules: ''})).toEqual({});
    });

    it.each(['bad name', 'a/b', '<script>', '-starts-with-a-dash', 'x'.repeat(256), 'é'])(
        'refuses the module name "%s"',
        name => {
            expect(validate({...valid, riskyModules: `good-one\n${name}`})).toEqual({riskyModules: 'error.riskyModules'});
        }
    );

    it('refuses more module names than the limit', () => {
        const names = Array.from({length: MAX_RISKY_MODULES + 1}, (_, index) => `module-${index}`);

        expect(validate({...valid, riskyModules: names.join('\n')})).toEqual({riskyModules: 'error.riskyModulesCount'});
    });

    it('reports each invalid field', () => {
        expect(Object.keys(validate({...valid, cacheTtl: 'x', riskyModules: 'a b c d e/'}))).toEqual(['cacheTtl', 'riskyModules']);
    });
});

describe('toVariables', () => {
    it('gives each setting as the text that the configuration takes', () => {
        const form = {
            cacheTtl: ' 0060 ',
            maxHealth: 'RED',
            riskyModules: 'a\nb, c',
            enabledChecks: {OperatingMode: false, KarafSshConsole: false, RiskyModules: true}
        };

        expect(toVariables(form, checks)).toEqual({
            pid: PID,
            cacheTtl: '60',
            maxHealth: 'RED',
            riskyModules: 'a,b,c',
            disabledChecks: 'OperatingMode,KarafSshConsole'
        });
    });

    it('leaves out an id that is no check id', () => {
        const form = {...toForm(settings), enabledChecks: {OperatingMode: true, KarafSshConsole: true, RiskyModules: true, NoSuchCheck: false}};

        expect(toVariables(form, checks).disabledChecks).toBe('');
    });

    it('names the configuration of the module', () => {
        expect(PID).toBe('org.jahia.community.hardeningreport');
    });
});

describe('isApplied', () => {
    const variables = {pid: PID, cacheTtl: '300', maxHealth: 'YELLOW', riskyModules: 'extended-groovy-console,osgi-configurations-manager', disabledChecks: 'KarafSshConsole'};
    const applied = {...settings, disabledChecks: ['KarafSshConsole'], unknownCheckIds: []};

    it('is true when the module applies each saved value', () => {
        expect(isApplied(applied, variables)).toBe(true);
    });

    it('does not depend on the order of the disabled checks', () => {
        expect(isApplied({...applied, disabledChecks: ['B', 'A']}, {...variables, disabledChecks: 'A,B'})).toBe(true);
    });

    it.each([
        ['cacheTtl', {cacheTtl: 60}],
        ['maxHealth', {maxHealth: 'RED'}],
        ['riskyModules', {riskyModules: ['extended-groovy-console']}],
        ['disabledChecks', {disabledChecks: []}],
        ['disabledChecks with an unknown id', {disabledChecks: ['KarafSshConsole', 'NoSuchCheck']}]
    ])('is false when %s differs', (_, change) => {
        expect(isApplied({...applied, ...change}, variables)).toBe(false);
    });

    it('is false without settings', () => {
        expect(isApplied(undefined, variables)).toBe(false);
    });
});

describe('isDirty', () => {
    const initial = toForm(settings);

    it('is false for the form of the settings', () => {
        expect(isDirty(toForm(settings), initial)).toBe(false);
    });

    it('ignores a change that gives the same values', () => {
        expect(isDirty({...initial, cacheTtl: ' 0300', riskyModules: 'extended-groovy-console, osgi-configurations-manager\n'}, initial)).toBe(false);
    });

    it.each([
        ['cacheTtl', {cacheTtl: '301'}],
        ['maxHealth', {maxHealth: 'GREEN'}],
        ['riskyModules', {riskyModules: 'a'}],
        ['enabledChecks', {enabledChecks: {OperatingMode: false, KarafSshConsole: false, RiskyModules: true}}]
    ])('is true when %s changes', (_, change) => {
        expect(isDirty({...initial, ...change}, initial)).toBe(true);
    });
});

describe('countDisabled', () => {
    it('counts the checks that the form leaves out', () => {
        expect(countDisabled(toForm(settings), checks)).toBe(1);
    });
});
