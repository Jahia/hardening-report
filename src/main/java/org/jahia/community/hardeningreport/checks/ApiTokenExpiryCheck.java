package org.jahia.community.hardeningreport.checks;

import org.jahia.community.hardeningreport.facts.BundleState;
import org.jahia.community.hardeningreport.facts.JahiaFacts;
import org.jahia.community.hardeningreport.facts.TokenStats;
import org.jahia.community.hardeningreport.model.CheckResult;
import org.jahia.community.hardeningreport.model.Severity;

public final class ApiTokenExpiryCheck implements HardeningCheck {
    private static final String MODULE = "personal-api-tokens";

    @Override
    public String id() {
        return "ApiTokenExpiry";
    }

    @Override
    public Severity severity() {
        return Severity.MEDIUM;
    }

    @Override
    public String description() {
        return "Checks that each active personal API token has an expiry date";
    }

    @Override
    public CheckResult evaluate(JahiaFacts facts) {
        if (facts.bundleState(MODULE) != BundleState.STARTED) {
            return CheckResult.pass("The module " + MODULE + " is not started, so no token gives access.");
        }
        TokenStats stats = facts.tokenStats();
        if (stats.getWithoutExpiry() == 0) {
            return CheckResult.pass("Each of the " + stats.getActive() + " active tokens checked has an expiry date.");
        }
        String bound = stats.isTruncated() ? "At least " : "";
        return CheckResult.warn(bound + stats.getWithoutExpiry() + " of " + stats.getActive()
                + " active tokens checked have no expiry date.", "Give each token an expiry date, or delete the "
                + "token and create one with an expiry date.");
    }
}
