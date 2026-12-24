package org.jahia.community.hardeningreport.service;

import org.jahia.community.hardeningreport.checks.HardeningCheck;
import org.jahia.community.hardeningreport.facts.JahiaFacts;
import org.jahia.community.hardeningreport.model.HardeningReport;
import org.jahia.community.hardeningreport.probes.HardeningProbe;
import org.jahia.modules.sam.Probe;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceRegistration;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Deactivate;
import org.osgi.service.component.annotations.Modified;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.metatype.annotations.Designate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Gives the hardening report, and registers one probe of Server Availability Manager for each enabled check.
 * The service reads the configuration of Jahia and changes nothing.
 */
@Component(service = HardeningReportService.class, immediate = true, configurationPid = HardeningReportService.PID)
@Designate(ocd = HardeningReportConfig.class)
public class HardeningReportService {
    public static final String PID = "org.jahia.community.hardeningreport";
    private static final Logger logger = LoggerFactory.getLogger(HardeningReportService.class);

    private final List<ServiceRegistration<Probe>> probes = new ArrayList<>();
    private BundleContext bundleContext;
    private volatile ReportEngine engine;
    private volatile ReportSettings settings;
    private JahiaFacts facts;

    @Reference
    public void setFacts(JahiaFacts facts) {
        this.facts = facts;
    }

    @Activate
    public synchronized void activate(BundleContext context, Map<String, Object> config) {
        bundleContext = context;
        engine = new ReportEngine(facts, Clock.systemUTC());
        apply(config);
    }

    @Modified
    public synchronized void modified(Map<String, Object> config) {
        apply(config);
    }

    @Deactivate
    public synchronized void deactivate() {
        unregisterProbes();
    }

    /**
     * @param refresh true to run the checks now, false to reuse a fresh report
     * @return the report of this node
     */
    public HardeningReport getReport(boolean refresh) {
        return engine.report(settings, refresh);
    }

    /** The set of probes follows the disabledChecks setting, so the probes are registered again on each change. */
    private void apply(Map<String, Object> config) {
        settings = ReportSettings.from(config);
        unregisterProbes();
        for (HardeningCheck check : ReportEngine.enabledChecks(settings)) {
            Probe probe = new HardeningProbe(check, () -> getReport(false), () -> settings.getMaxHealth());
            probes.add(bundleContext.registerService(Probe.class, probe, null));
        }
        logger.info("Hardening report: {} probes registered", probes.size());
    }

    private void unregisterProbes() {
        for (ServiceRegistration<Probe> registration : probes) {
            try {
                registration.unregister();
            } catch (IllegalStateException e) {
                logger.debug("A hardening probe was already unregistered", e);
            }
        }
        probes.clear();
    }
}
