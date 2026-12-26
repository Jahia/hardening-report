import React, {useState} from 'react';
import PropTypes from 'prop-types';
import {useQuery} from '@apollo/client';
import {useTranslation} from 'react-i18next';
import {Loader} from '@jahia/moonstone';
import {ActionButton} from '../ActionButton';
import {NAMESPACE} from '../constants';
import styles from '../styles.module.css';
import {GET_REPORT, readReport} from './ReportPanel.gql';
import {countByStatus, formatTime, globalStatus, leftOut, STATUSES, statusOf} from './reportModel';

// A status never shows by its colour alone: each mark holds the word of the status and a symbol.
const SYMBOLS = {PASS: '✓', UNKNOWN: '?', ERROR: '⚠', WARN: '!', FAIL: '✕', NONE: '–'};

const CHECK = PropTypes.shape({
    id: PropTypes.string.isRequired,
    severity: PropTypes.string.isRequired,
    description: PropTypes.string,
    status: PropTypes.string,
    message: PropTypes.string,
    remediation: PropTypes.string
});

const StatusMark = ({status}) => (
    <span className={[styles.status, styles[`status${status}`]].join(' ')}>
        <span aria-hidden="true" className={styles.statusSymbol}>{SYMBOLS[status]}</span>
        {status !== 'NONE' && <span>{status}</span>}
    </span>
);

StatusMark.propTypes = {
    status: PropTypes.string.isRequired
};

const GlobalStatus = ({report, runState, onRun}) => {
    const {t, i18n} = useTranslation(NAMESPACE);
    const {checks} = report;
    const global = globalStatus(checks);
    const counts = countByStatus(checks);
    const disabled = leftOut(report.settings);
    const running = runState === 'running';

    return (
        <section className={styles.section} aria-labelledby="hr-report-global-title">
            <h2 id="hr-report-global-title" className={styles.sectionTitle}>{t('report.globalTitle')}</h2>
            <p className={styles.global}>
                <StatusMark status={global}/> <span>{t(`report.global.${global}`)}</span>
            </p>
            <ul className={styles.counts} aria-label={t('report.countsLabel')}>
                {[...STATUSES].reverse().map(status => (
                    <li key={status} className={styles.count}>
                        <StatusMark status={status}/> <span className={styles.countValue}>{counts[status]}</span>
                    </li>
                ))}
            </ul>
            <p>
                <span>{t('report.checkedAt')}</span>{' '}
                <time dateTime={report.checkedAt}>{formatTime(report.checkedAt, i18n.language)}</time>
            </p>
            {disabled.length > 0 && (
                <p className={styles.warning}>
                    <span>{t('report.leftOut')}</span> <code className={styles.code}>{disabled.join(', ')}</code>
                </p>
            )}
            <div className={styles.actions}>
                <div className={styles.buttons}>
                    <ActionButton type="button" color="accent" label={t('report.run')} isUnavailable={running} onClick={onRun}/>
                </div>
                {/* The two regions stay in the page, so that a screen reader says each new message. */}
                <output className={runState === 'updated' ? styles.saved : styles.quiet}>
                    {running && t('report.running')}
                    {runState === 'updated' && t('report.updated')}
                </output>
                <div role="alert" className={runState === 'failed' ? styles.failure : styles.quiet}>
                    {runState === 'failed' && <><strong>{t('error.prefix')}</strong> {t('report.runError')}</>}
                </div>
            </div>
        </section>
    );
};

GlobalStatus.propTypes = {
    report: PropTypes.shape({
        checkedAt: PropTypes.string,
        checks: PropTypes.arrayOf(CHECK).isRequired,
        settings: PropTypes.shape({
            checks: PropTypes.arrayOf(PropTypes.shape({id: PropTypes.string.isRequired, enabled: PropTypes.bool}))
        })
    }).isRequired,
    runState: PropTypes.string.isRequired,
    onRun: PropTypes.func.isRequired
};

const ChecksTable = ({checks}) => {
    const {t} = useTranslation(NAMESPACE);
    return (
        <section className={styles.section} aria-labelledby="hr-report-checks-title">
            <h2 id="hr-report-checks-title" className={styles.sectionTitle}>{t('report.checksTitle')}</h2>
            {/* The cells break their text at any place, so the table is never wider than the page and needs no scroll. */}
            <table className={styles.table} aria-labelledby="hr-report-checks-title">
                <thead>
                    <tr>
                        <th scope="col">{t('report.column.check')}</th>
                        <th scope="col">{t('report.column.severity')}</th>
                        <th scope="col">{t('report.column.status')}</th>
                        <th scope="col">{t('report.column.message')}</th>
                        <th scope="col">{t('report.column.fix')}</th>
                    </tr>
                </thead>
                <tbody>
                    {checks.map(check => (
                        <tr key={check.id}>
                            <th scope="row">
                                <span className={styles.checkId}>{check.id}</span>
                                {/* The module gives the descriptions, the messages and the fixes in English only. */}
                                <span lang="en" className={styles.checkDescription}>{check.description}</span>
                            </th>
                            <td>{t(`severity.${check.severity}`)}</td>
                            <td><StatusMark status={statusOf(check)}/></td>
                            <td lang="en">{check.message}</td>
                            {check.remediation ? <td lang="en">{check.remediation}</td> : <td>{t('report.noFix')}</td>}
                        </tr>
                    ))}
                </tbody>
            </table>
        </section>
    );
};

ChecksTable.propTypes = {
    checks: PropTypes.arrayOf(CHECK).isRequired
};

const Legend = () => {
    const {t} = useTranslation(NAMESPACE);
    return (
        <section className={styles.section} aria-labelledby="hr-report-legend-title">
            <h2 id="hr-report-legend-title" className={styles.sectionTitle}>{t('report.legendTitle')}</h2>
            <dl className={styles.legend}>
                {[...STATUSES].reverse().map(status => (
                    <div key={status} className={styles.legendRow}>
                        <dt><StatusMark status={status}/></dt>
                        <dd>{t(`report.status.${status}`)}</dd>
                    </div>
                ))}
            </dl>
        </section>
    );
};

const Loading = () => {
    const {t} = useTranslation(NAMESPACE);
    return (
        <output className={styles.loading}>
            {/* The loader has the role status and no name: the text beside it is the message. */}
            <span aria-hidden="true"><Loader size="big"/></span>
            <span>{t('report.loading')}</span>
        </output>
    );
};

const LoadError = ({onRetry}) => {
    const {t} = useTranslation(NAMESPACE);
    return (
        <div className={styles.loadError}>
            <p role="alert" className={styles.failure}>
                <strong>{t('error.prefix')}</strong> {t('report.loadError')}
            </p>
            <ActionButton type="button" variant="outlined" label={t('report.retry')} onClick={onRetry}/>
        </div>
    );
};

LoadError.propTypes = {
    onRetry: PropTypes.func.isRequired
};

/** The report of the module: the global status, then the result of each check. */
export const ReportPanel = () => {
    const {t} = useTranslation(NAMESPACE);
    // The screen has two queries on the same field, so the answers stay out of the cache of the page:
    // in the cache, each answer could remove the other one and start a new request.
    const {data, loading, refetch} = useQuery(GET_REPORT, {variables: {refresh: false}, fetchPolicy: 'no-cache'});
    const [runState, setRunState] = useState('idle');
    const [retrying, setRetrying] = useState(false);
    const report = readReport(data);

    const run = async () => {
        setRunState('running');
        try {
            const answer = await refetch({refresh: true});
            if (answer?.error || !readReport(answer?.data)) {
                throw answer?.error ?? new Error('The answer holds no report');
            }

            setRunState('updated');
        } catch (error) {
            console.error('hardening-report: the checks did not run', error);
            setRunState('failed');
        }
    };

    const retry = async () => {
        setRetrying(true);
        try {
            await refetch({refresh: false});
        } catch (error) {
            console.error('hardening-report: the report could not be read', error);
        }

        setRetrying(false);
    };

    if (!report) {
        return loading || retrying ? <Loading/> : <LoadError onRetry={retry}/>;
    }

    return (
        <div className={styles.form}>
            <p className={styles.intro}>{t('report.intro')}</p>
            <GlobalStatus report={report} runState={runState} onRun={run}/>
            <ChecksTable checks={report.checks}/>
            <Legend/>
        </div>
    );
};
