import {describe, expect, it, vi} from 'vitest';
import {APPLY_ATTEMPTS, APPLY_INTERVAL_MS, readAppliedOnce, saveSettings} from './saveSettings';
import {PID} from './settingsModel';

const variables = {pid: PID, cacheTtl: '60', maxHealth: 'RED', riskyModules: 'a', disabledChecks: ''};
const applied = {cacheTtl: 60, maxHealth: 'RED', riskyModules: ['a'], disabledChecks: [], unknownCheckIds: [], checks: []};
const earlier = {...applied, maxHealth: 'YELLOW'};

const stored = {data: {admin: {jahia: {configuration: {cacheTtl: '300'}}}}};
const answer = settings => ({data: {admin: {jahia: {hardeningReport: {settings}}}}});
const noWait = vi.fn(() => Promise.resolve());

describe('saveSettings', () => {
    it('stores the values, then gives the settings once the module applies them', async () => {
        const mutate = vi.fn().mockResolvedValue(stored);
        const refetch = vi.fn().mockResolvedValueOnce(answer(earlier)).mockResolvedValueOnce(answer(applied));

        const result = await saveSettings({mutate, refetch, variables, wait: noWait});

        expect(mutate).toHaveBeenCalledExactlyOnceWith({variables});
        expect(refetch).toHaveBeenCalledTimes(2);
        expect(noWait).toHaveBeenCalledExactlyOnceWith(APPLY_INTERVAL_MS);
        expect(result).toEqual({applied: true, settings: applied});
    });

    it('stops after the last attempt when the module does not apply the values', async () => {
        const mutate = vi.fn().mockResolvedValue(stored);
        const refetch = vi.fn().mockResolvedValue(answer(earlier));

        const result = await saveSettings({mutate, refetch, variables, wait: noWait});

        expect(refetch).toHaveBeenCalledTimes(APPLY_ATTEMPTS);
        expect(result).toEqual({applied: false, settings: earlier});
    });

    it('goes on when one reading of the settings fails', async () => {
        const mutate = vi.fn().mockResolvedValue(stored);
        const refetch = vi.fn().mockRejectedValueOnce(new Error('network')).mockResolvedValueOnce(answer(applied));

        const result = await saveSettings({mutate, refetch, variables, wait: noWait});

        expect(result).toEqual({applied: true, settings: applied});
    });

    it('fails when Jahia answers no configuration, and reads no settings', async () => {
        const mutate = vi.fn().mockResolvedValue({data: {admin: {jahia: {configuration: null}}}});
        const refetch = vi.fn();

        await expect(saveSettings({mutate, refetch, variables, wait: noWait})).rejects.toThrow('stored');
        expect(refetch).not.toHaveBeenCalled();
    });

    it('fails when the mutation fails', async () => {
        const mutate = vi.fn().mockRejectedValue(new Error('refused'));

        await expect(saveSettings({mutate, refetch: vi.fn(), variables, wait: noWait})).rejects.toThrow('refused');
    });

    it('waits with a timer by default', async () => {
        vi.useFakeTimers();
        const mutate = vi.fn().mockResolvedValue(stored);
        const refetch = vi.fn().mockResolvedValueOnce(answer(earlier)).mockResolvedValueOnce(answer(applied));

        const pending = saveSettings({mutate, refetch, variables});
        await vi.advanceTimersByTimeAsync(APPLY_INTERVAL_MS);

        await expect(pending).resolves.toEqual({applied: true, settings: applied});
        vi.useRealTimers();
    });
});

describe('readAppliedOnce', () => {
    it('reads the settings one time, and says that the module applies the values', async () => {
        const refetch = vi.fn().mockResolvedValue(answer(applied));

        expect(await readAppliedOnce({refetch, variables})).toEqual({applied: true, settings: applied});
        expect(refetch).toHaveBeenCalledTimes(1);
    });

    it('says that the module does not apply the values, with no second reading', async () => {
        const refetch = vi.fn().mockResolvedValue(answer(earlier));

        expect(await readAppliedOnce({refetch, variables})).toEqual({applied: false, settings: earlier});
        expect(refetch).toHaveBeenCalledTimes(1);
    });

    it('says that the module does not apply the values when the reading fails', async () => {
        const refetch = vi.fn().mockRejectedValue(new Error('network'));

        expect(await readAppliedOnce({refetch, variables})).toEqual({applied: false, settings: undefined});
    });
});
