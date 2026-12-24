package org.jahia.community.hardeningreport.checks;

import org.jahia.community.hardeningreport.facts.BundleState;
import org.jahia.community.hardeningreport.facts.JahiaFacts;
import org.jahia.community.hardeningreport.model.CheckResult;
import org.jahia.community.hardeningreport.model.Severity;

import java.util.Map;
import java.util.Optional;

/**
 * The switches of CSRF Guard. Each one is on when its key is absent, and on only for the value {@code true}: the
 * module compares the value with {@code true} and takes every other value as off. So the check reports each
 * value that is not {@code true}, and not only {@code false}. The OWASP library differs on one point: it takes
 * its default, on, for a blank value.
 */
public final class CsrfGuardCheck extends AbstractHardeningCheck {
    static final String GLOBAL_PID = "org.jahia.modules.jahiacsrfguard.global";
    static final String OWASP_PID = "org.owasp.csrfguard";
    private static final String MODULE = "jahia-csrf-guard";
    private static final String GLOBAL_FILE = GLOBAL_PID + ".cfg";
    private static final String OWASP_FILE = OWASP_PID + ".cfg";

    public CsrfGuardCheck() {
        super("CsrfGuard", Severity.HIGH,
                "Checks that the jahia-csrf-guard module is started and switched on");
    }

    @Override
    public CheckResult evaluate(JahiaFacts facts) {
        if (facts.bundleState(MODULE) != BundleState.STARTED) {
            return CheckResult.fail("The module " + MODULE + " is not started.", "Start the module " + MODULE + ".");
        }
        Optional<Map<String, String>> global = facts.configuration(GLOBAL_PID);
        if (Configs.isPresentAndNotTrue(global, "jahia.csrf-guard.enabled")) {
            return CheckResult.fail("CSRF Guard is switched off.",
                    "Set jahia.csrf-guard.enabled=true in " + GLOBAL_FILE + ".");
        }
        if (Configs.isSetAndNotTrue(facts.configuration(OWASP_PID), "org.owasp.csrfguard.Enabled")) {
            return CheckResult.fail("The OWASP CSRFGuard library is switched off.",
                    "Set org.owasp.csrfguard.Enabled=true in " + OWASP_FILE + ".");
        }
        if (Configs.isPresentAndNotTrue(global, "jahia.csrf-guard.crossSiteWriteProtection.enabled")) {
            return CheckResult.warn("The protection against write requests from another site is off.",
                    "Set jahia.csrf-guard.crossSiteWriteProtection.enabled=true in " + GLOBAL_FILE + ".");
        }
        return CheckResult.pass("CSRF Guard is started and switched on.");
    }
}
