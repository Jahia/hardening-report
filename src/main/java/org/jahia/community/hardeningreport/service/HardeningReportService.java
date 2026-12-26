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
import java.util.concurrent.atomic.AtomicReference;

/**
 * Gives the hardening report, and registers one probe of Server Availability Manager for each enabled check.
 * The service reads the configuration of Jahia and writes nothing itself. One check calls the MFA modules, which
 * can then write their own record of the root account: see {@link JahiaFacts#rootSecondFactors()}.
 */
@Component(service = HardeningReportService.class, immediate = true, configurationPid = HardeningReportService.PID)
@Designate(ocd = HardeningReportConfig.class)
public class HardeningReportService {
    public static final String PID = "org.jahia.community.hardeningreport";
    private static final Logger logger = LoggerFactory.getLogger(HardeningReportService.class);

    private final List<ServiceRegistration<Probe>> probes = new ArrayList<>();
    private BundleContext bundleContext;
    private final AtomicReference<ReportEngine> engine = new AtomicReference<>();
    private final AtomicReference<ReportSettings> settings = new AtomicReference<>();
    private JahiaFacts facts;
    private final Clock clock;

    public HardeningReportService() {
        this(Clock.systemUTC());
    }

    HardeningReportService(Clock clock) {
        this.clock = clock;
    }

    @Reference
    public void setFacts(JahiaFacts facts) {
        this.facts = facts;
    }

    @Activate
    public synchronized void activate(BundleContext context, Map<String, Object> config) {
        bundleContext = context;
        engine.set(new ReportEngine(facts, clock));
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
     * @param refresh true to run the checks now, false to reuse a fresh report. A report less than one second old
     *                is reused in both cases.
     * @return the report of this node
     */
    public HardeningReport getReport(boolean refresh) {
        return engine.get().report(settings.get(), refresh);
    }

    /** @return the settings that the report and the probes use now */
    public ReportSettings getSettings() {
        return settings.get();
    }

    /** The set of probes follows the disabledChecks setting, so the probes are registered again on each change. */
    private void apply(Map<String, Object> config) {
        ReportSettings applied = ReportSettings.from(config);
        settings.set(applied);
        unregisterProbes();
        for (HardeningCheck check : ReportEngine.enabledChecks(applied)) {
            Probe probe = new HardeningProbe(check, () -> getReport(false), () -> settings.get().getMaxHealth());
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
