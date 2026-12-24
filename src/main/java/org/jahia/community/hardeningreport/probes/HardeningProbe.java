package org.jahia.community.hardeningreport.probes;

import org.jahia.community.hardeningreport.checks.HardeningCheck;
import org.jahia.community.hardeningreport.model.CheckOutcome;
import org.jahia.community.hardeningreport.model.CheckResult;
import org.jahia.community.hardeningreport.model.HardeningReport;
import org.jahia.community.hardeningreport.model.Status;
import org.jahia.modules.sam.Probe;
import org.jahia.modules.sam.ProbeSeverity;
import org.jahia.modules.sam.ProbeStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * The probe of one check. It reads the result of its check in the current report.
 *
 * <p>A failed check is RED only when the settings allow RED. A RED probe makes /modules/healthcheck answer an
 * error status, and a load balancer can then take every node out for a finding that a restart does not fix.
 * A check that failed to run is YELLOW at most, and a probe never throws: Server Availability Manager shows a
 * probe that throws as RED. So the probe catches each exception and each Error, a fatal error of the JVM
 * included, and answers "Not checked".
 */
public final class HardeningProbe implements Probe {
    public static final String NAME_PREFIX = "Hardening";
    private static final String NOT_CHECKED = "Not checked: ";
    private static final String FIX = " Fix: ";
    private static final Logger logger = LoggerFactory.getLogger(HardeningProbe.class);

    private final HardeningCheck check;
    private final Supplier<HardeningReport> report;
    private final Supplier<Status> maxHealth;

    /**
     * @param report    gives the current report
     * @param maxHealth gives the worst check status that the probe shows
     */
    public HardeningProbe(HardeningCheck check, Supplier<HardeningReport> report, Supplier<Status> maxHealth) {
        this.check = check;
        this.report = report;
        this.maxHealth = maxHealth;
    }

    @Override
    public String getName() {
        return NAME_PREFIX + check.id();
    }

    @Override
    public String getDescription() {
        return check.description();
    }

    @Override
    public ProbeSeverity getDefaultSeverity() {
        return ProbeSeverity.valueOf(check.severity().name());
    }

    // The catch of Error is deliberate: Server Availability Manager shows a probe that throws as RED.
    @SuppressWarnings("java:S1181")
    @Override
    public ProbeStatus getStatus() {
        try {
            return statusIn(report.get());
        } catch (RuntimeException | Error e) {
            // The probe is the last frame of the module, so it also catches an Error that the engine lets through,
            // such as a StackOverflowError in a module that a check calls.
            logger.warn("The hardening probe {} could not read its report", getName(), e);
            // The message of the exception stays in the log: it can hold a path or a query.
            return new ProbeStatus(NOT_CHECKED + "the report could not be built (" + e.getClass().getSimpleName()
                    + ")." + FIX + "Read the cause in the Jahia log.", healthWithoutReport());
        }
    }

    private ProbeStatus statusIn(HardeningReport current) {
        Optional<CheckOutcome> outcome = current.find(check.id());
        if (outcome.isEmpty()) {
            return new ProbeStatus(NOT_CHECKED + "the check is disabled.", ProbeStatus.Health.GREEN);
        }
        CheckResult result = outcome.get().getResult();
        switch (result.getStatus()) {
            case PASS:
                return new ProbeStatus(result.getMessage(), ProbeStatus.Health.GREEN);
            case UNKNOWN:
                return new ProbeStatus(NOT_CHECKED + result.getMessage(), ProbeStatus.Health.GREEN);
            default:
                return new ProbeStatus(result.getMessage() + FIX + result.getRemediation(),
                        health(result.getStatus(), maxHealth.get()));
        }
    }

    /**
     * @param status WARN, FAIL or ERROR
     * @param cap    the worst check status that the probe shows: PASS keeps every probe GREEN
     * @return RED only for a failed check when the settings allow RED, YELLOW for the rest
     */
    private static ProbeStatus.Health health(Status status, Status cap) {
        if (cap == Status.PASS) {
            return ProbeStatus.Health.GREEN;
        }
        return status == Status.FAIL && cap == Status.FAIL ? ProbeStatus.Health.RED : ProbeStatus.Health.YELLOW;
    }

    /** The health of a probe that has no report: as for a check that failed to run, and YELLOW without settings. */
    // The catch of Error is deliberate: this method runs in the catch block of getStatus, which must not throw.
    @SuppressWarnings("java:S1181")
    private ProbeStatus.Health healthWithoutReport() {
        try {
            return health(Status.ERROR, maxHealth.get());
        } catch (RuntimeException | Error e) {
            logger.warn("The hardening probe {} could not read the highest health of the settings", getName(), e);
            return ProbeStatus.Health.YELLOW;
        }
    }
}
