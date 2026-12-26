// The form of the settings as plain data: how a setting becomes a field value, which values are
// valid, and which text the OSGi configuration takes. The functions hold no state.

/** The OSGi configuration of the module. */
export const PID = 'org.jahia.community.hardeningreport';

/** The values of maxHealth, from the lowest health to the highest. */
export const HEALTH_LEVELS = ['GREEN', 'YELLOW', 'RED'];

/** The highest cache duration that the form takes, in seconds: about 68 years. */
export const MAX_CACHE_TTL = 2147483647;

export const MAX_RISKY_MODULES = 100;

const WHOLE_NUMBER = /^\d{1,10}$/;

// A symbolic name of an OSGi bundle: ASCII letters, digits, ".", "_" and "-", 255 characters at most.
const SYMBOLIC_NAME = /^\w[\w.-]{0,254}$/;

/** @returns the field values that show these settings */
export const toForm = settings => ({
    cacheTtl: String(settings.cacheTtl),
    maxHealth: settings.maxHealth,
    riskyModules: settings.riskyModules.join('\n'),
    enabledChecks: Object.fromEntries(settings.checks.map(check => [check.id, check.enabled]))
});

/** @returns the module names of the text: one for each line or comma, each one once */
export const parseRiskyModules = text => [...new Set(text.split(/[\n,]/).map(name => name.trim()).filter(Boolean))];

const cacheTtlOf = text => {
    const trimmed = text.trim();
    if (!WHOLE_NUMBER.test(trimmed)) {
        return null;
    }

    const seconds = Number(trimmed);
    return seconds <= MAX_CACHE_TTL ? seconds : null;
};

const riskyModulesError = text => {
    const names = parseRiskyModules(text);
    if (names.length > MAX_RISKY_MODULES) {
        return 'error.riskyModulesCount';
    }

    return names.every(name => SYMBOLIC_NAME.test(name)) ? null : 'error.riskyModules';
};

/** @returns one translation key for each invalid field, and an empty object for a valid form */
export const validate = form => {
    const errors = {};
    if (cacheTtlOf(form.cacheTtl) === null) {
        errors.cacheTtl = 'error.cacheTtl';
    }

    if (!HEALTH_LEVELS.includes(form.maxHealth)) {
        errors.maxHealth = 'error.maxHealth';
    }

    const riskyModules = riskyModulesError(form.riskyModules);
    if (riskyModules) {
        errors.riskyModules = riskyModules;
    }

    return errors;
};

const disabledIds = (form, checks) => checks.filter(check => !form.enabledChecks[check.id]).map(check => check.id);

/** @returns how many checks of the module the form leaves out */
export const countDisabled = (form, checks) => disabledIds(form, checks).length;

/**
 * @param form a valid form
 * @param checks every check of the module. An id of the earlier configuration that is no check id is
 *               not in this list, so the save removes it.
 * @returns the variables of the mutation: each setting as the text that the configuration takes
 */
export const toVariables = (form, checks) => ({
    pid: PID,
    cacheTtl: String(cacheTtlOf(form.cacheTtl)),
    maxHealth: form.maxHealth,
    riskyModules: parseRiskyModules(form.riskyModules).join(','),
    disabledChecks: disabledIds(form, checks).join(',')
});

const sorted = values => [...values].sort((a, b) => a.localeCompare(b)).join(',');

/** @returns true when the module applies each value that the mutation saved */
export const isApplied = (settings, variables) => Boolean(settings) &&
    String(settings.cacheTtl) === variables.cacheTtl &&
    settings.maxHealth === variables.maxHealth &&
    settings.riskyModules.join(',') === variables.riskyModules &&
    sorted(settings.disabledChecks) === sorted(variables.disabledChecks.split(',').filter(Boolean));

const comparable = form => JSON.stringify([
    cacheTtlOf(form.cacheTtl) ?? form.cacheTtl,
    form.maxHealth,
    parseRiskyModules(form.riskyModules),
    Object.keys(form.enabledChecks).sort((a, b) => a.localeCompare(b)).map(id => [id, Boolean(form.enabledChecks[id])])
]);

/** @returns true when the form holds other values than the initial form */
export const isDirty = (form, initial) => comparable(form) !== comparable(initial);
