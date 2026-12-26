// The report as plain data: the order of the statuses and what the screen computes from the checks.

/** The statuses of a check in the order of the module, from the best one to the worst one. */
export const STATUSES = ['PASS', 'UNKNOWN', 'ERROR', 'WARN', 'FAIL'];

/**
 * @param {{status?: string}} check
 * @returns {string} the status of the check. A status that this screen does not know reads as UNKNOWN,
 *          so that a status of a later version of the module never shows as a success.
 */
export const statusOf = check => (STATUSES.includes(check.status) ? check.status : 'UNKNOWN');

/**
 * @param {Array<{status?: string}>} checks the checks of the report
 * @returns {string} the worst status of the checks, and NONE when no check runs
 */
export const globalStatus = checks => {
    const worst = Math.max(-1, ...checks.map(check => STATUSES.indexOf(statusOf(check))));
    return worst < 0 ? 'NONE' : STATUSES[worst];
};

/**
 * @param {Array<{status?: string}>} checks the checks of the report
 * @returns {Record<string, number>} the number of checks for each status
 */
export const countByStatus = checks => Object.fromEntries(
    STATUSES.map(status => [status, checks.filter(check => statusOf(check) === status).length])
);

/**
 * @param {{checks: Array<{id: string, enabled: boolean}>}} [settings] the settings that the module applies
 * @returns {string[]} the ids of the checks that the settings disable
 */
export const leftOut = settings => (settings?.checks ?? []).filter(check => !check.enabled).map(check => check.id);

const formatter = language => {
    const options = {dateStyle: 'long', timeStyle: 'medium'};
    try {
        return new Intl.DateTimeFormat(language, options);
    } catch {
        return new Intl.DateTimeFormat(undefined, options);
    }
};

/**
 * @param {string} isoTime the time of the report, as the module gives it
 * @param {string} language the language tag of the user
 * @returns {string} the time in the form of that language, and the text itself when it is no time
 */
export const formatTime = (isoTime, language) => {
    const time = new Date(isoTime);
    return Number.isNaN(time.getTime()) ? isoTime : formatter(language).format(time);
};
