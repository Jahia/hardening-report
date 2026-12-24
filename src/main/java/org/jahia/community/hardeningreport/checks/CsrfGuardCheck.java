package org.jahia.community.hardeningreport.checks;

import org.jahia.community.hardeningreport.facts.BundleState;
import org.jahia.community.hardeningreport.facts.JahiaFacts;
import org.jahia.community.hardeningreport.model.CheckResult;
import org.jahia.community.hardeningreport.model.Severity;

import java.util.Map;
import java.util.Optional;

public final class CsrfGuardCheck implements HardeningCheck {
    static final String GLOBAL_PID = "org.jahia.modules.jahiacsrfguard.global";
    static final String OWASP_PID = "org.owasp.csrfguard";
    private static final String MODULE = "jahia-csrf-guard";

    @Override
    public String id() {
        return "CsrfGuard";
    }

    @Override
    public Severity severity() {
        return Severity.HIGH;
    }

    @Override
    public String description() {
        return "Checks that the jahia-csrf-guard module is started and switched on";
    }

    @Override
    public CheckResult evaluate(JahiaFacts facts) {
        if (facts.bundleState(MODULE) != BundleState.STARTED) {
            return CheckResult.fail("The module " + MODULE + " is not started.", "Start the module " + MODULE + ".");
        }
        Optional<Map<String, String>> global = facts.configuration(GLOBAL_PID);
        if (Configs.isFalse(global, "jahia.csrf-guard.enabled")) {
            return CheckResult.fail("CSRF Guard is switched off.",
                    "Set jahia.csrf-guard.enabled=true in " + GLOBAL_PID + ".cfg.");
        }
        if (Configs.isFalse(facts.configuration(OWASP_PID), "org.owasp.csrfguard.Enabled")) {
            return CheckResult.fail("The OWASP CSRFGuard library is switched off.",
                    "Set org.owasp.csrfguard.Enabled=true in " + OWASP_PID + ".cfg.");
        }
        if (Configs.isFalse(global, "jahia.csrf-guard.crossSiteWriteProtection.enabled")) {
            return CheckResult.warn("The protection against write requests from another site is off.",
                    "Set jahia.csrf-guard.crossSiteWriteProtection.enabled=true in " + GLOBAL_PID + ".cfg.");
        }
        return CheckResult.pass("CSRF Guard is started and switched on.");
    }
}
