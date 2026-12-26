import {describe, expect, it} from 'vitest';
import en from '../main/resources/javascript/locales/en.json';
import fr from '../main/resources/javascript/locales/fr.json';

const keys = (node, prefix = '') => Object.entries(node).flatMap(([key, value]) =>
    (typeof value === 'string' ? [`${prefix}${key}`] : keys(value, `${prefix}${key}.`)));

const placeholders = text => (text.match(/{{\w+}}/g) ?? []).sort((a, b) => a.localeCompare(b));
const textOf = (locale, key) => key.split('.').reduce((node, part) => node[part], locale);

describe('the locale files', () => {
    it('hold the same keys in English and in French', () => {
        expect(keys(fr)).toEqual(keys(en));
    });

    it('hold a text for each key', () => {
        for (const locale of [en, fr]) {
            for (const key of keys(locale)) {
                expect(textOf(locale, key).trim(), key).not.toBe('');
            }
        }
    });

    it('use the same values in a French text as in the English one', () => {
        for (const key of keys(en)) {
            expect(placeholders(textOf(fr, key)), key).toEqual(placeholders(textOf(en, key)));
        }
    });
});
