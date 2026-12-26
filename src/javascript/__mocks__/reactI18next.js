// A test double of react-i18next that gives the English text of the module. A key with no text
// fails the test, so a component cannot ask for a text that the locale file does not hold.
import en from '../../main/resources/javascript/locales/en.json';

export const translate = (key, values = {}) => {
    const text = key.split('.').reduce((node, part) => (node === undefined ? undefined : node[part]), en);
    if (typeof text !== 'string') {
        throw new TypeError(`The English locale has no text for the key "${key}"`);
    }

    return text.replace(/{{(\w+)}}/g, (_, name) => String(values[name]));
};

const i18n = {language: 'en'};

export const useTranslation = () => ({t: translate, i18n});
