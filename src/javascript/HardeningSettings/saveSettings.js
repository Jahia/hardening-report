import {readSettings} from './HardeningSettings.gql';
import {isApplied} from './settingsModel';

/** Jahia applies a new configuration a moment after the write, so the screen reads the settings again. */
export const APPLY_ATTEMPTS = 20;
export const APPLY_INTERVAL_MS = 500;

const timer = milliseconds => new Promise(resolve => {
    setTimeout(resolve, milliseconds);
});

const readApplied = async ({refetch, variables, wait, attempt}) => {
    // A reading that fails counts as a reading of the earlier settings: the values are stored already.
    const settings = await refetch().then(answer => readSettings(answer?.data), () => undefined);
    if (isApplied(settings, variables)) {
        return {applied: true, settings};
    }

    if (attempt >= APPLY_ATTEMPTS) {
        return {applied: false, settings};
    }

    await wait(APPLY_INTERVAL_MS);
    return readApplied({refetch, variables, wait, attempt: attempt + 1});
};

/**
 * Stores the settings with the configuration mutation of Jahia, then waits until the module applies them.
 *
 * @param mutate the function of useMutation(SAVE_SETTINGS)
 * @param refetch the function of useQuery(GET_SETTINGS)
 * @param variables the variables of the mutation
 * @returns {Promise<{applied: boolean, settings: object}>} the last settings that the module gave, and
 *          whether they are the stored ones. The promise fails when Jahia did not store the values.
 */
export const saveSettings = async ({mutate, refetch, variables, wait = timer}) => {
    const result = await mutate({variables});
    if (!result?.data?.admin?.jahia?.configuration) {
        throw new Error('The configuration was not stored');
    }

    return readApplied({refetch, variables, wait, attempt: 1});
};
