import React, {useRef, useState} from 'react';
import PropTypes from 'prop-types';
import {useMutation, useQuery} from '@apollo/client';
import {useTranslation} from 'react-i18next';
import {Loader} from '@jahia/moonstone';
import {ActionButton} from '../ActionButton';
import {NAMESPACE} from '../constants';
import styles from '../styles.module.css';
import {GET_SETTINGS, readSettings, SAVE_SETTINGS} from './HardeningSettings.gql';
import {readAppliedOnce, saveSettings} from './saveSettings';
import {countDisabled, HEALTH_LEVELS, isDirty, toForm, toVariables, validate} from './settingsModel';

// The order of the fields on the screen: an invalid save moves to the first invalid one.
const FIELD_ORDER = ['cacheTtl', 'maxHealth', 'riskyModules'];

const nothing = () => {};

const ids = (...parts) => parts.filter(Boolean).join(' ');

const CHECK = PropTypes.shape({
    id: PropTypes.string.isRequired,
    severity: PropTypes.string.isRequired,
    description: PropTypes.string,
    enabled: PropTypes.bool
});

const FieldError = ({id, message}) => {
    const {t} = useTranslation(NAMESPACE);
    return message ? (
        <p id={id} className={styles.error}>
            <strong>{t('error.prefix')}</strong> {t(message)}
        </p>
    ) : null;
};

FieldError.propTypes = {
    id: PropTypes.string.isRequired,
    message: PropTypes.string
};

const CacheSection = ({value, error, isBusy, inputRef, onChange}) => {
    const {t} = useTranslation(NAMESPACE);
    return (
        <section className={styles.section} aria-labelledby="hr-cache-title">
            <h2 id="hr-cache-title" className={styles.sectionTitle}>{t('cacheTtl.title')}</h2>
            <label className={styles.label} htmlFor="hr-cache-ttl">{t('cacheTtl.label')}</label>
            <p id="hr-cache-ttl-hint" className={styles.hint}>{t('cacheTtl.hint')}</p>
            <input
                ref={inputRef}
                required
                id="hr-cache-ttl"
                className={styles.input}
                type="text"
                inputMode="numeric"
                autoComplete="off"
                maxLength={12}
                value={value}
                aria-disabled={isBusy || undefined}
                aria-invalid={Boolean(error)}
                aria-describedby={ids('hr-cache-ttl-hint', error && 'hr-cache-ttl-error')}
                onChange={event => onChange({cacheTtl: event.target.value})}
            />
            <FieldError id="hr-cache-ttl-error" message={error}/>
        </section>
    );
};

CacheSection.propTypes = {
    value: PropTypes.string.isRequired,
    error: PropTypes.string,
    isBusy: PropTypes.bool.isRequired,
    inputRef: PropTypes.func.isRequired,
    onChange: PropTypes.func.isRequired
};

const HealthSection = ({value, error, isBusy, inputRef, onChange}) => {
    const {t} = useTranslation(NAMESPACE);
    return (
        <section className={styles.section} aria-labelledby="hr-health-title">
            <h2 id="hr-health-title" className={styles.sectionTitle}>{t('maxHealth.title')}</h2>
            <p id="hr-health-hint" className={styles.hint}>{t('maxHealth.hint')}</p>
            <div
                role="radiogroup"
                className={styles.options}
                aria-labelledby="hr-health-title"
                aria-describedby={ids('hr-health-hint', error && 'hr-health-error')}
                aria-invalid={Boolean(error)}
            >
                {HEALTH_LEVELS.map((level, index) => (
                    <div key={level} className={styles.option}>
                        <input
                            ref={index === 0 ? inputRef : undefined}
                            id={`hr-health-${level}`}
                            className={styles.choice}
                            type="radio"
                            name="hr-max-health"
                            value={level}
                            checked={value === level}
                            aria-disabled={isBusy || undefined}
                            aria-describedby={ids(`hr-health-${level}-description`, level === 'RED' && value === 'RED' && 'hr-health-red-warning')}
                            onChange={() => onChange({maxHealth: level})}
                        />
                        <label className={styles.optionLabel} htmlFor={`hr-health-${level}`}>{t(`maxHealth.${level}.label`)}</label>
                        <p id={`hr-health-${level}-description`} className={styles.optionDescription}>
                            {t(`maxHealth.${level}.description`)}
                        </p>
                    </div>
                ))}
            </div>
            <FieldError id="hr-health-error" message={error}/>
            {value === 'RED' && <p id="hr-health-red-warning" className={styles.warning}>{t('maxHealth.redWarning')}</p>}
        </section>
    );
};

HealthSection.propTypes = {
    value: PropTypes.string.isRequired,
    error: PropTypes.string,
    isBusy: PropTypes.bool.isRequired,
    inputRef: PropTypes.func.isRequired,
    onChange: PropTypes.func.isRequired
};

const ModulesSection = ({value, error, isBusy, inputRef, onChange}) => {
    const {t} = useTranslation(NAMESPACE);
    return (
        <section className={styles.section} aria-labelledby="hr-modules-title">
            <h2 id="hr-modules-title" className={styles.sectionTitle}>{t('riskyModules.title')}</h2>
            <label className={styles.label} htmlFor="hr-risky-modules">{t('riskyModules.label')}</label>
            <p id="hr-risky-modules-hint" className={styles.hint}>{t('riskyModules.hint')}</p>
            <textarea
                ref={inputRef}
                id="hr-risky-modules"
                className={styles.textarea}
                rows={5}
                spellCheck={false}
                autoComplete="off"
                value={value}
                aria-disabled={isBusy || undefined}
                aria-invalid={Boolean(error)}
                aria-describedby={ids('hr-risky-modules-hint', error && 'hr-risky-modules-error')}
                onChange={event => onChange({riskyModules: event.target.value})}
            />
            <FieldError id="hr-risky-modules-error" message={error}/>
        </section>
    );
};

ModulesSection.propTypes = {
    value: PropTypes.string.isRequired,
    error: PropTypes.string,
    isBusy: PropTypes.bool.isRequired,
    inputRef: PropTypes.func.isRequired,
    onChange: PropTypes.func.isRequired
};

const ChecksSection = ({checks, enabledChecks, disabledCount, unknownCheckIds, isBusy, onChange}) => {
    const {t} = useTranslation(NAMESPACE);
    return (
        <section className={styles.section} aria-labelledby="hr-checks-title">
            <h2 id="hr-checks-title" className={styles.sectionTitle}>{t('checks.title')}</h2>
            <p id="hr-checks-hint" className={styles.hint}>{t('checks.hint')}</p>
            <p className={styles.summary}>{t('checks.summary', {enabled: checks.length - disabledCount, total: checks.length})}</p>
            {disabledCount > 0 && <p className={styles.warning}>{t('checks.disabledWarning', {count: disabledCount})}</p>}
            {unknownCheckIds.length > 0 && (
                <p className={styles.warning}>
                    <span>{t('checks.unknownIds')}</span> <code className={styles.code}>{unknownCheckIds.join(', ')}</code>
                </p>
            )}
            <fieldset className={`${styles.fieldset} ${styles.options}`} aria-labelledby="hr-checks-title" aria-describedby="hr-checks-hint">
                {checks.map(check => (
                    <div key={check.id} className={styles.option}>
                        <input
                            id={`hr-check-${check.id}`}
                            className={styles.choice}
                            type="checkbox"
                            checked={Boolean(enabledChecks[check.id])}
                            aria-disabled={isBusy || undefined}
                            aria-describedby={`hr-check-${check.id}-description`}
                            onChange={event => onChange({enabledChecks: {...enabledChecks, [check.id]: event.target.checked}})}
                        />
                        <label className={styles.optionLabel} htmlFor={`hr-check-${check.id}`}>{check.id}</label>
                        <p id={`hr-check-${check.id}-description`} className={styles.optionDescription}>
                            <span>{t('checks.severity', {severity: t(`severity.${check.severity}`)})}</span>{' '}
                            {/* The module gives the descriptions in English only. */}
                            <span lang="en">{check.description}</span>
                        </p>
                    </div>
                ))}
            </fieldset>
        </section>
    );
};

ChecksSection.propTypes = {
    checks: PropTypes.arrayOf(CHECK).isRequired,
    enabledChecks: PropTypes.objectOf(PropTypes.bool).isRequired,
    disabledCount: PropTypes.number.isRequired,
    unknownCheckIds: PropTypes.arrayOf(PropTypes.string).isRequired,
    isBusy: PropTypes.bool.isRequired,
    onChange: PropTypes.func.isRequired
};

// The states of the form in which a request runs. The form then takes no change and no second request.
const BUSY = new Set(['saving', 'reading']);

const SettingsForm = ({settings, onSave, onRead, onSaved}) => {
    const {t} = useTranslation(NAMESPACE);
    const [applied, setApplied] = useState(settings);
    const [form, setForm] = useState(() => toForm(settings));
    // The values that a discard puts back: the settings that Jahia holds.
    const [baseline, setBaseline] = useState(() => toForm(settings));
    const [errors, setErrors] = useState({});
    const [status, setStatus] = useState('idle');
    const fields = useRef({});
    const stored = useRef(null);
    const formElement = useRef(null);
    const {checks} = applied;
    const busy = BUSY.has(status);
    const dirty = isDirty(form, baseline);

    const change = patch => {
        // A change during a request would be lost when the answer fills the form.
        if (busy) {
            return;
        }

        const next = {...form, ...patch};
        setForm(next);
        setStatus('idle');
        // After a refused save, each change checks the form again, so that a corrected field loses its error.
        setErrors(current => (Object.keys(current).length > 0 ? validate(next) : current));
    };

    const discard = () => {
        setForm(baseline);
        setErrors({});
        setStatus('idle');
    };

    const show = result => {
        const next = toForm(result.settings);
        setApplied(result.settings);
        setForm(next);
        setBaseline(next);
        setStatus('saved');
        onSaved();
    };

    const submit = async event => {
        event.preventDefault();
        if (busy) {
            return;
        }

        const found = validate(form);
        setErrors(found);
        const firstInvalid = FIELD_ORDER.find(name => found[name]);
        if (firstInvalid) {
            setStatus('invalid');
            fields.current[firstInvalid]?.focus();
            return;
        }

        setStatus('saving');
        try {
            const variables = toVariables(form, checks);
            const result = await onSave(variables);
            if (result.applied) {
                show(result);
                return;
            }

            // Jahia holds the new values, and this node does not apply them yet. The form keeps them.
            stored.current = variables;
            setBaseline(form);
            setStatus('pending');
            onSaved();
        } catch (error) {
            console.error('hardening-report: the settings were not saved', error);
            setStatus('error');
        }
    };

    const readAgain = async () => {
        setStatus('reading');
        const result = await onRead(stored.current);
        if (result.applied) {
            show(result);
            // The button of the new reading leaves the page, so the focus moves to the button that stays.
            formElement.current?.querySelector('button[type="submit"]')?.focus();
            return;
        }

        setStatus('pending');
    };

    const field = name => element => {
        fields.current[name] = element;
    };

    return (
        <form ref={formElement} noValidate className={styles.form} aria-label={t('settings.formLabel')} aria-busy={busy} onSubmit={submit}>
            <p className={styles.intro}>{t('settings.intro')} {t('settings.node')}</p>
            <CacheSection value={form.cacheTtl} error={errors.cacheTtl} isBusy={busy} inputRef={field('cacheTtl')} onChange={change}/>
            <HealthSection value={form.maxHealth} error={errors.maxHealth} isBusy={busy} inputRef={field('maxHealth')} onChange={change}/>
            <ModulesSection value={form.riskyModules} error={errors.riskyModules} isBusy={busy} inputRef={field('riskyModules')} onChange={change}/>
            <ChecksSection
                checks={checks}
                enabledChecks={form.enabledChecks}
                disabledCount={countDisabled(form, checks)}
                unknownCheckIds={applied.unknownCheckIds}
                isBusy={busy}
                onChange={change}
            />
            <div className={styles.actions}>
                {/* The two regions stay in the page, so that a screen reader says each new message. */}
                <output className={status === 'saved' || status === 'pending' ? styles[status] : styles.quiet}>
                    {status === 'saving' && t('status.saving')}
                    {status === 'reading' && t('status.reading')}
                    {status === 'saved' && t('status.saved')}
                    {status === 'pending' && t('status.pending')}
                </output>
                <div role="alert" className={status === 'invalid' || status === 'error' ? styles.failure : styles.quiet}>
                    {status === 'invalid' && <><strong>{t('error.prefix')}</strong> {t('error.summary')}</>}
                    {status === 'error' && <><strong>{t('error.prefix')}</strong> {t('error.save')}</>}
                </div>
                <div className={styles.buttons}>
                    <ActionButton type="submit" color="accent" label={t('settings.save')} isUnavailable={busy}/>
                    <ActionButton
                        type="button"
                        variant="outlined"
                        label={t('settings.discard')}
                        isUnavailable={busy || !dirty}
                        onClick={discard}
                    />
                    {(status === 'pending' || status === 'reading') && (
                        <ActionButton
                            type="button"
                            variant="outlined"
                            label={t('settings.retry')}
                            isUnavailable={busy}
                            onClick={readAgain}
                        />
                    )}
                </div>
            </div>
        </form>
    );
};

SettingsForm.propTypes = {
    settings: PropTypes.shape({
        cacheTtl: PropTypes.number.isRequired,
        maxHealth: PropTypes.string.isRequired,
        riskyModules: PropTypes.arrayOf(PropTypes.string).isRequired,
        unknownCheckIds: PropTypes.arrayOf(PropTypes.string).isRequired,
        checks: PropTypes.arrayOf(CHECK).isRequired
    }).isRequired,
    onSave: PropTypes.func.isRequired,
    onRead: PropTypes.func.isRequired,
    onSaved: PropTypes.func.isRequired
};

const Loading = () => {
    const {t} = useTranslation(NAMESPACE);
    return (
        <output className={styles.loading}>
            {/* The loader has the role status and no name: the text beside it is the message. */}
            <span aria-hidden="true"><Loader size="big"/></span>
            <span>{t('settings.loading')}</span>
        </output>
    );
};

const LoadError = ({onRetry}) => {
    const {t} = useTranslation(NAMESPACE);
    return (
        <div className={styles.loadError}>
            <p role="alert" className={styles.failure}>
                <strong>{t('error.prefix')}</strong> {t('settings.loadError')}
            </p>
            <ActionButton type="button" variant="outlined" label={t('settings.retry')} onClick={onRetry}/>
        </div>
    );
};

LoadError.propTypes = {
    onRetry: PropTypes.func.isRequired
};

/**
 * The settings of the module: the panel shows the settings that the module applies, and saves new ones.
 *
 * @param {{onSaved?: () => void}} props onSaved runs after each save that Jahia stored
 */
export const HardeningSettings = ({onSaved = nothing}) => {
    // The screen has two queries on the same field, so the answers stay out of the cache of the page:
    // in the cache, each answer could remove the other one and start a new request.
    const {data, loading, refetch} = useQuery(GET_SETTINGS, {fetchPolicy: 'no-cache'});
    const [mutate] = useMutation(SAVE_SETTINGS, {fetchPolicy: 'no-cache'});
    const [retrying, setRetrying] = useState(false);
    const settings = readSettings(data);

    const retry = async () => {
        setRetrying(true);
        try {
            await refetch();
        } catch (error) {
            console.error('hardening-report: the settings could not be read', error);
        }

        setRetrying(false);
    };

    if (settings) {
        return (
            <SettingsForm
                settings={settings}
                onSave={variables => saveSettings({mutate, refetch, variables})}
                onRead={variables => readAppliedOnce({refetch, variables})}
                onSaved={onSaved}
            />
        );
    }

    return loading || retrying ? <Loading/> : <LoadError onRetry={retry}/>;
};

HardeningSettings.propTypes = {
    onSaved: PropTypes.func
};
