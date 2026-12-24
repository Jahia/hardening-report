package org.jahia.community.hardeningreport.checks;

import org.jahia.community.hardeningreport.facts.JahiaFacts;
import org.jahia.community.hardeningreport.model.CheckResult;
import org.jahia.community.hardeningreport.model.Severity;

public final class CorsOriginsCheck implements HardeningCheck {
    static final String API_SECURITY_PID = "org.jahia.bundles.api.security";
    private static final String WILDCARD = "*";

    @Override
    public String id() {
        return "CorsOrigins";
    }

    @Override
    public Severity severity() {
        return Severity.HIGH;
    }

    @Override
    public String description() {
        return "Checks that the CORS setting of the API does not allow every origin";
    }

    @Override
    public CheckResult evaluate(JahiaFacts facts) {
        if (Configs.list(Configs.value(facts.configuration(API_SECURITY_PID), "cors.allowed.origins")).contains(WILDCARD)) {
            return CheckResult.fail("Every origin is allowed by cors.allowed.origins of " + API_SECURITY_PID + ".",
                    "Replace * with the list of the origins that call the API.");
        }
        return CheckResult.pass("The CORS setting of the API allows named origins only.");
    }
}
