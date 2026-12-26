import React, {useRef, useState} from 'react';
import {useMutation, useQuery} from '@apollo/client';
import {useTranslation} from 'react-i18next';
import {Button, Loader} from '@jahia/moonstone';
import {NAMESPACE} from '../constants';
import styles from '../styles.module.css';
import {GET_SETTINGS, readSettings, SAVE_SETTINGS} from './HardeningSettings.gql';
import {saveSettings} from './saveSettings';
import {countDisabled, HEALTH_LEVELS, isDirty, toForm, toVariables, validate} from './settingsModel';

// The order of the fields on the screen: an invalid save moves to the first invalid one.
const FIELD_ORDER = ['cacheTtl', 'maxHealth', 'riskyModules'];

const nothing = () => {};

const ids = (...parts) => parts.filter(Boolean).join(' ');

const FieldError = ({id, message}) => {
    const {t} = useTranslation(NAMESPACE);
    return message ? (
        <p id={id} className={styles.error}>
            <strong>{t('error.prefix')}</strong> {t(message)}
        </p>
    ) : null;
};

const CacheSection = ({value, error, inputRef, onChange}) => {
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
                aria-invalid={Boolean(error)}
                aria-describedby={ids('hr-cache-ttl-hint', error && 'hr-cache-ttl-error')}
                onChange={event => onChange({cacheTtl: event.target.value})}
            />
            <FieldError id="hr-cache-ttl-error" message={error}/>
        </section>
    );
};

const HealthSection = ({value, error, inputRef, onChange}) => {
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
                            aria-describedby={`hr-health-${level}-description`}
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
            {value === 'RED' && <p className={styles.warning}>{t('maxHealth.redWarning')}</p>}
        </section>
    );
};

const ModulesSection = ({value, error, inputRef, onChange}) => {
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
                aria-invalid={Boolean(error)}
                aria-describedby={ids('hr-risky-modules-hint', error && 'hr-risky-modules-error')}
                onChange={event => onChange({riskyModules: event.target.value})}
            />
            <FieldError id="hr-risky-modules-error" message={error}/>
        </section>
    );
};

const ChecksSection = ({checks, enabledChecks, disabledCount, unknownCheckIds, onChange}) => {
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
            <div role="group" className={styles.options} aria-labelledby="hr-checks-title" aria-describedby="hr-checks-hint">
                {checks.map(check => (
                    <div key={check.id} className={styles.option}>
                        <input
                            id={`hr-check-${check.id}`}
                            className={styles.choice}
                            type="checkbox"
                            checked={Boolean(enabledChecks[check.id])}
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
            </div>
        </section>
    );
};

const SettingsForm = ({settings, onSave, onSaved}) => {
    const {t} = useTranslation(NAMESPACE);
    const [applied, setApplied] = useState(settings);
    const [form, setForm] = useState(() => toForm(settings));
    const [errors, setErrors] = useState({});
    const [status, setStatus] = useState('idle');
    const fields = useRef({});
    const {checks} = applied;
    const saving = status === 'saving';

    const change = patch => {
        const next = {...form, ...patch};
        setForm(next);
        setStatus('idle');
        // After a refused save, each change checks the form again, so that a corrected field loses its error.
        setErrors(current => (Object.keys(current).length > 0 ? validate(next) : current));
    };

    const discard = () => {
        setForm(toForm(applied));
        setErrors({});
        setStatus('idle');
    };

    const submit = async event => {
        event.preventDefault();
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
            const result = await onSave(toVariables(form, checks));
            if (result.applied) {
                setApplied(result.settings);
                setForm(toForm(result.settings));
            }

            onSaved();

            setStatus(result.applied ? 'saved' : 'pending');
        } catch (error) {
            console.error('hardening-report: the settings were not saved', error);
            setStatus('error');
        }
    };

    const field = name => element => {
        fields.current[name] = element;
    };

    return (
        <form noValidate className={styles.form} aria-label={t('settings.formLabel')} onSubmit={submit}>
            <p className={styles.intro}>{t('settings.intro')} {t('settings.node')}</p>
            <CacheSection value={form.cacheTtl} error={errors.cacheTtl} inputRef={field('cacheTtl')} onChange={change}/>
            <HealthSection value={form.maxHealth} error={errors.maxHealth} inputRef={field('maxHealth')} onChange={change}/>
            <ModulesSection value={form.riskyModules} error={errors.riskyModules} inputRef={field('riskyModules')} onChange={change}/>
            <ChecksSection
                checks={checks}
                enabledChecks={form.enabledChecks}
                disabledCount={countDisabled(form, checks)}
                unknownCheckIds={applied.unknownCheckIds}
                onChange={change}
            />
            <div className={styles.actions}>
                {/* The two regions stay in the page, so that a screen reader says each new message. */}
                <div role="status" className={status === 'saved' || status === 'pending' ? styles[status] : styles.quiet}>
                    {saving && t('status.saving')}
                    {status === 'saved' && t('status.saved')}
                    {status === 'pending' && t('status.pending')}
                </div>
                <div role="alert" className={status === 'invalid' || status === 'error' ? styles.failure : styles.quiet}>
                    {status === 'invalid' && <><strong>{t('error.prefix')}</strong> {t('error.summary')}</>}
                    {status === 'error' && <><strong>{t('error.prefix')}</strong> {t('error.save')}</>}
                </div>
                <div className={styles.buttons}>
                    {/* The Button of moonstone calls onClick in every case, so the button that submits needs one. */}
                    <Button type="submit" size="big" color="accent" label={t('settings.save')} isDisabled={saving} onClick={nothing}/>
                    <Button
                        type="button"
                        size="big"
                        variant="outlined"
                        label={t('settings.discard')}
                        isDisabled={saving || !isDirty(form, toForm(applied))}
                        onClick={discard}
                    />
                </div>
            </div>
        </form>
    );
};

const Loading = () => {
    const {t} = useTranslation(NAMESPACE);
    return (
        <div role="status" className={styles.loading}>
            {/* The loader has the role status and no name: the text beside it is the message. */}
            <span aria-hidden="true"><Loader size="big"/></span>
            <p>{t('settings.loading')}</p>
        </div>
    );
};

const LoadError = ({onRetry}) => {
    const {t} = useTranslation(NAMESPACE);
    return (
        <div className={styles.loadError}>
            <p role="alert" className={styles.failure}>
                <strong>{t('error.prefix')}</strong> {t('settings.loadError')}
            </p>
            <Button type="button" size="big" variant="outlined" label={t('settings.retry')} onClick={onRetry}/>
        </div>
    );
};

/**
 * The settings of the module: the panel shows the settings that the module applies, and saves new ones.
 *
 * @param {{onSaved?: () => void}} props onSaved runs after each save that Jahia stored
 */
export const HardeningSettings = ({onSaved = nothing}) => {
    const {data, loading, refetch} = useQuery(GET_SETTINGS, {fetchPolicy: 'network-only'});
    const [mutate] = useMutation(SAVE_SETTINGS);
    const settings = readSettings(data);

    if (settings) {
        return <SettingsForm settings={settings} onSave={variables => saveSettings({mutate, refetch, variables})} onSaved={onSaved}/>;
    }

    return loading ? <Loading/> : <LoadError onRetry={() => refetch()}/>;
};
