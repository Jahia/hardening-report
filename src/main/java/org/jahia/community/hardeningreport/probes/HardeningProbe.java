package org.jahia.community.hardeningreport.probes;

import org.jahia.community.hardeningreport.checks.HardeningCheck;
import org.jahia.community.hardeningreport.model.CheckOutcome;
import org.jahia.community.hardeningreport.model.CheckResult;
import org.jahia.community.hardeningreport.model.HardeningReport;
import org.jahia.community.hardeningreport.model.Status;
import org.jahia.modules.sam.Probe;
import org.jahia.modules.sam.ProbeSeverity;
import org.jahia.modules.sam.ProbeStatus;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * The probe of one check. It reads the result of its check in the current report.
 *
 * <p>A failed check is RED only when the settings allow RED. A RED probe makes /modules/healthcheck answer an
 * error status, and a load balancer can then take every node out for a finding that a restart does not fix.
 */
public final class HardeningProbe implements Probe {
    public static final String NAME_PREFIX = "Hardening";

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

    @Override
    public ProbeStatus getStatus() {
        Optional<CheckOutcome> outcome = report.get().find(check.id());
        if (outcome.isEmpty()) {
            return new ProbeStatus("Not checked: the check is disabled.", ProbeStatus.Health.GREEN);
        }
        CheckResult result = outcome.get().getResult();
        switch (result.getStatus()) {
            case PASS:
                return new ProbeStatus(result.getMessage(), ProbeStatus.Health.GREEN);
            case UNKNOWN:
                return new ProbeStatus("Not checked: " + result.getMessage(), ProbeStatus.Health.GREEN);
            default:
                return new ProbeStatus(result.getMessage() + " Fix: " + result.getRemediation(), health(result.getStatus()));
        }
    }

    private ProbeStatus.Health health(Status status) {
        Status cap = maxHealth.get();
        Status shown = status.compareTo(cap) > 0 ? cap : status;
        if (shown == Status.FAIL) {
            return ProbeStatus.Health.RED;
        }
        return shown == Status.WARN ? ProbeStatus.Health.YELLOW : ProbeStatus.Health.GREEN;
    }
}
