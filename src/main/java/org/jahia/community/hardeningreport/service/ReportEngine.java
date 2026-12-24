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
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * Runs the checks and keeps the last report. Server Availability Manager reads each probe on each health check, so
 * the report is reused for the cache duration: one health check then reads one report.
 */
public final class ReportEngine {
    /**
     * A report younger than this is reused, even for a refresh and for a cache duration of zero. The checks read
     * the repository under the lock that every probe waits for, so they must not run for each request.
     */
    static final Duration MIN_REPORT_AGE = Duration.ofSeconds(1);
    /** The search for the root cause of a failure follows this many causes at most. */
    static final int MAX_CAUSE_DEPTH = 16;
    private static final String ERROR_FIX = "Read the cause in the Jahia log: search for the id of the check.";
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
     * @param refresh true to run the checks now, unless the last report is younger than {@link #MIN_REPORT_AGE}
     * @return the last report when it is fresh and computed with the same settings, a new report otherwise
     */
    public synchronized HardeningReport report(ReportSettings settings, boolean refresh) {
        if (canReuse(settings, refresh)) {
            return cached;
        }
        cached = compute(settings);
        cachedSettings = settings;
        return cached;
    }

    /** New settings always give a new report, so that a change of the settings shows at once. */
    private boolean canReuse(ReportSettings settings, boolean refresh) {
        if (cached == null || !settings.equals(cachedSettings)) {
            return false;
        }
        Duration age = Duration.between(cached.getCheckedAt(), clock.instant());
        if (age.isNegative()) {
            // The clock went back: the age of the report is not known.
            return false;
        }
        if (age.compareTo(MIN_REPORT_AGE) < 0) {
            return true;
        }
        return !refresh && age.compareTo(settings.getCacheTtl()) < 0;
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

    /**
     * One check that fails to run must not hide the others, so its failure becomes an ERROR result. A linkage
     * error counts too: a check reads classes of other modules, and a new version of one of them can remove a
     * method. An ERROR is not an UNKNOWN: a check that fails to run sees nothing, and somebody must look at it.
     * A fatal error of the JVM, such as an OutOfMemoryError, is not caught: it is not the failure of one check.
     */
    private CheckResult run(HardeningCheck check) {
        try {
            return check.evaluate(facts);
        } catch (RuntimeException | LinkageError e) {
            logger.warn("The hardening check {} failed to run", check.id(), e);
            // The message of the exception stays in the log: it can hold a path or a query.
            return CheckResult.error("The check failed to run (" + classNameOf(rootCause(e)) + ").", ERROR_FIX);
        }
    }

    /**
     * Most failures arrive inside an exception of this module, whose class tells nothing: the root cause does.
     * The search stops at a cause that it has already met, and after {@link #MAX_CAUSE_DEPTH} causes.
     *
     * @return the last cause of the chain, or the failure itself when it has no cause
     */
    static Throwable rootCause(Throwable failure) {
        Set<Throwable> met = Collections.newSetFromMap(new IdentityHashMap<>());
        Throwable root = failure;
        met.add(root);
        for (int depth = 0; depth < MAX_CAUSE_DEPTH; depth++) {
            Throwable cause = root.getCause();
            if (cause == null || !met.add(cause)) {
                break;
            }
            root = cause;
        }
        return root;
    }

    /** @return the simple name of the class, or its full name for a class that has no simple name */
    static String classNameOf(Throwable failure) {
        String simpleName = failure.getClass().getSimpleName();
        return simpleName.isEmpty() ? failure.getClass().getName() : simpleName;
    }
}
