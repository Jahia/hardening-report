import React, {useState} from 'react';
import {useTranslation} from 'react-i18next';
import {Header, LayoutContent} from '@jahia/moonstone';
import {NAMESPACE} from '../constants';
import styles from '../styles.module.css';
import {HardeningSettings} from '../HardeningSettings/HardeningSettings';
import {ReportPanel} from './ReportPanel';
import {panelId, tabId, Tabs} from './Tabs';

const VIEWS = ['report', 'settings'];

/**
 * The administration screen of the module, with one tab for the report and one for the settings.
 * Both panels stay in the page, so that a look at the report does not lose a change of the settings
 * that is not saved yet.
 */
export const HardeningReportAdmin = () => {
    const {t} = useTranslation(NAMESPACE);
    const [selected, setSelected] = useState(VIEWS[0]);
    // New settings give a new report, so each save makes the report panel read the report again.
    const [reportVersion, setReportVersion] = useState(0);
    const panels = {
        report: <ReportPanel key={reportVersion}/>,
        settings: <HardeningSettings onSaved={() => setReportVersion(version => version + 1)}/>
    };

    return (
        <LayoutContent
            header={<Header title={t('label.title')}/>}
            content={(
                <div id="hr-screen" className={styles.page}>
                    <Tabs
                        label={t('tabs.label')}
                        tabs={VIEWS.map(id => ({id, label: t(`tabs.${id}`)}))}
                        selected={selected}
                        onSelect={setSelected}
                    />
                    {VIEWS.map(id => (
                        <div
                            key={id}
                            role="tabpanel"
                            id={panelId(id)}
                            className={styles.panel}
                            aria-labelledby={tabId(id)}
                            hidden={selected !== id}
                            tabIndex={0}
                        >
                            {panels[id]}
                        </div>
                    ))}
                </div>
            )}
        />
    );
};

export default HardeningReportAdmin;
