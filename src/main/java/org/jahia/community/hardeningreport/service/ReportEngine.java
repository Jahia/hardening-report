package org.jahia.community.hardeningreport.service;

import org.jahia.community.hardeningreport.checks.Checks;
import org.jahia.community.hardeningreport.checks.HardeningCheck;
import org.jahia.community.hardeningreport.facts.JahiaFacts;
import org.jahia.community.hardeningreport.model.CheckOutcome;
import org.jahia.community.hardeningreport.model.CheckResult;
import org.jahia.community.hardeningreport.model.HardeningReport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Runs the checks and keeps the last report. Server Availability Manager reads each probe on each health check, so
 * the report is reused for the cache duration: one health check then runs the checks once at most.
 */
public final class ReportEngine {
    private static final Logger logger = LoggerFactory.getLogger(ReportEngine.class);

    private final JahiaFacts facts;
    private final Clock clock;
    private HardeningReport cached;
    private ReportSettings cachedSettings;

    public ReportEngine(JahiaFacts facts, Clock clock) {
        this.facts = facts;
        this.clock = clock;
    }

    /**
     * @param refresh true to run the checks now
     * @return the last report when it is fresh and computed with the same settings, a new report otherwise
     */
    public synchronized HardeningReport report(ReportSettings settings, boolean refresh) {
        if (!refresh && cached != null && settings.equals(cachedSettings)
                && Duration.between(cached.getCheckedAt(), clock.instant()).compareTo(settings.getCacheTtl()) < 0) {
            return cached;
        }
        cached = compute(settings);
        cachedSettings = settings;
        return cached;
    }

    /** @return the checks that these settings enable */
    public static List<HardeningCheck> enabledChecks(ReportSettings settings) {
        List<HardeningCheck> enabled = new ArrayList<>();
        for (HardeningCheck check : Checks.all(settings.getRiskyModules())) {
            if (!settings.getDisabledChecks().contains(check.id())) {
                enabled.add(check);
            }
        }
        return enabled;
    }

    private HardeningReport compute(ReportSettings settings) {
        List<CheckOutcome> outcomes = new ArrayList<>();
        for (HardeningCheck check : enabledChecks(settings)) {
            outcomes.add(new CheckOutcome(check.id(), check.severity(), check.description(), run(check)));
        }
        return new HardeningReport(clock.instant(), outcomes);
    }

    /** One check that fails must not hide the others, so its failure becomes an UNKNOWN result. */
    private CheckResult run(HardeningCheck check) {
        try {
            return check.evaluate(facts);
        } catch (RuntimeException e) {
            logger.warn("The hardening check {} could not read its input", check.id(), e);
            // The message of the exception stays in the log: it can hold a path or a query.
            return CheckResult.unknown("The check could not read its input (" + e.getClass().getSimpleName()
                    + "). The Jahia log gives the cause.");
        }
    }
}
