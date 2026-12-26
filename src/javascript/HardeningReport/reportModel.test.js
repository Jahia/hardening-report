import {describe, expect, it} from 'vitest';
import {countByStatus, formatTime, globalStatus, leftOut, STATUSES, statusOf} from './reportModel';

const check = status => ({id: `Check${status}`, status});

describe('STATUSES', () => {
    it('has the order of the module, from the best status to the worst', () => {
        expect(STATUSES).toEqual(['PASS', 'UNKNOWN', 'ERROR', 'WARN', 'FAIL']);
    });
});

describe('statusOf', () => {
    it.each(STATUSES)('keeps the status %s', status => {
        expect(statusOf(check(status))).toBe(status);
    });

    it('reads a status that the screen does not know as UNKNOWN', () => {
        expect(statusOf(check('LATER'))).toBe('UNKNOWN');
        expect(statusOf({id: 'NoStatus'})).toBe('UNKNOWN');
    });
});

describe('globalStatus', () => {
    it.each([
        [['PASS', 'PASS'], 'PASS'],
        [['PASS', 'UNKNOWN'], 'UNKNOWN'],
        [['UNKNOWN', 'ERROR', 'PASS'], 'ERROR'],
        [['ERROR', 'WARN', 'UNKNOWN'], 'WARN'],
        [['WARN', 'FAIL', 'ERROR', 'PASS'], 'FAIL']
    ])('is the worst status of %j: %s', (statuses, expected) => {
        expect(globalStatus(statuses.map(check))).toBe(expected);
    });

    it('is NONE when no check runs', () => {
        expect(globalStatus([])).toBe('NONE');
    });
});

describe('countByStatus', () => {
    it('counts the checks of each status, also the statuses with no check', () => {
        expect(countByStatus(['PASS', 'FAIL', 'PASS', 'LATER'].map(check)))
            .toEqual({PASS: 2, UNKNOWN: 1, ERROR: 0, WARN: 0, FAIL: 1});
    });
});

describe('leftOut', () => {
    it('gives the ids of the checks that the settings disable', () => {
        expect(leftOut({checks: [{id: 'A', enabled: true}, {id: 'B', enabled: false}, {id: 'C', enabled: false}]})).toEqual(['B', 'C']);
    });

    it('gives no id without settings', () => {
        expect(leftOut(undefined)).toEqual([]);
    });
});

describe('formatTime', () => {
    it('writes the time in the language of the user', () => {
        const text = formatTime('2026-12-23T10:00:00Z', 'en');

        expect(text).toContain('2026');
        expect(text).not.toBe('2026-12-23T10:00:00Z');
    });

    it('keeps a text that is not a time as it is', () => {
        expect(formatTime('not a time', 'en')).toBe('not a time');
    });

    it('falls back to the default language for a language tag that is not valid', () => {
        expect(formatTime('2026-12-23T10:00:00Z', 'not a language')).toContain('2026');
    });
});
