package org.jahia.community.hardeningreport.checks;

import org.jahia.community.hardeningreport.facts.BundleState;
import org.jahia.community.hardeningreport.facts.JahiaFacts;
import org.jahia.community.hardeningreport.facts.TokenStats;
import org.jahia.community.hardeningreport.model.CheckResult;
import org.jahia.community.hardeningreport.model.Severity;

public final class ApiTokenExpiryCheck extends AbstractHardeningCheck {
    private static final String MODULE = "personal-api-tokens";

    public ApiTokenExpiryCheck() {
        super("ApiTokenExpiry", Severity.MEDIUM,
                "Checks that each active personal API token has an expiry date");
    }

    @Override
    public CheckResult evaluate(JahiaFacts facts) {
        if (facts.bundleState(MODULE) != BundleState.STARTED) {
            return CheckResult.pass("The module " + MODULE + " is not started, so no token gives access.");
        }
        TokenStats stats = facts.tokenStats();
        if (stats.getWithoutExpiry() > 0) {
            String bound = stats.isTruncated() ? "At least " : "";
            return CheckResult.warn(bound + stats.getWithoutExpiry() + " active tokens have no expiry date.",
                    "Give each token an expiry date, or delete the token and create one with an expiry date.");
        }
        if (stats.isTruncated()) {
            // No pass on a part of the tokens: a token without expiry date can be among the ones not read.
            return CheckResult.warn("The check did not read every token: the token search stopped at its limit, and"
                    + " no token read so far is active without an expiry date.",
                    "Delete the tokens that are not in use, then check that each remaining token has an expiry date.");
        }
        return CheckResult.pass("No active token is without an expiry date.");
    }
}
