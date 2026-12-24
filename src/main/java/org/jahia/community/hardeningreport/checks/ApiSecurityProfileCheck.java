package org.jahia.community.hardeningreport.checks;

import org.jahia.community.hardeningreport.facts.JahiaFacts;
import org.jahia.community.hardeningreport.model.CheckResult;
import org.jahia.community.hardeningreport.model.Severity;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;

public final class ApiSecurityProfileCheck implements HardeningCheck {
    private static final String PID = CorsOriginsCheck.API_SECURITY_PID;
    private static final String FIX = "Set security.profile=default and security.legacyMode=false in " + PID + ".cfg.";

    @Override
    public String id() {
        return "ApiSecurityProfile";
    }

    @Override
    public Severity severity() {
        return Severity.HIGH;
    }

    @Override
    public String description() {
        return "Checks that the API security filter uses its default profile";
    }

    @Override
    public CheckResult evaluate(JahiaFacts facts) {
        Optional<Map<String, String>> config = facts.configuration(PID);
        String profile = Configs.value(config, "security.profile").toLowerCase(Locale.ROOT);
        switch (profile) {
            case "open":
                return CheckResult.fail("The API security profile is open, which relaxes the access rules of the API.", FIX);
            case "compat":
                return CheckResult.warn("The API security profile is compat, which is deprecated.", FIX);
            case "off":
                return CheckResult.warn("The API security profile is off: only your own authorization files protect "
                        + "the API.", "Check that your authorization files cover every API, or set security.profile=default.");
            default:
                break;
        }
        if (Configs.isTrue(config, "security.legacyMode")) {
            return CheckResult.warn("The API security filter runs in legacy mode.", FIX);
        }
        return CheckResult.pass("The API security filter uses its default profile.");
    }
}
