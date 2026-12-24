package org.jahia.community.hardeningreport.checks;

import org.jahia.community.hardeningreport.facts.BundleState;
import org.jahia.community.hardeningreport.facts.JahiaFacts;
import org.jahia.community.hardeningreport.model.CheckResult;
import org.jahia.community.hardeningreport.model.Severity;

import java.util.Map;
import java.util.Optional;

/**
 * The direct login of the root account. Jahia always allows it: only the module jahia-sudo can refuse it, and
 * root is then reached through an elevation. The check asks the running module for the state that applies now,
 * because the module ignores {@code rootLogin = deny} while no rule has root as its target.
 */
public final class RootDirectLoginCheck implements HardeningCheck {
    static final String PID = "org.jahia.community.sudo";
    static final String MODULE = "jahia-sudo";
    private static final String MODE_KEY = "rootLogin";
    private static final String MODE_DENY = "deny";
    private static final String ALLOWED_IPS_KEY = "rootLogin.allowedIps";
    private static final String OPEN = "The root account can sign in directly";
    private static final String FIX = "Add a rule that has root as its target, then set rootLogin = deny, in "
            + PID + ".cfg.";

    @Override
    public String id() {
        return "RootDirectLogin";
    }

    @Override
    public Severity severity() {
        // LOW: a stock Jahia has no means to refuse this login, so the check warns on each one.
        return Severity.LOW;
    }

    @Override
    public String description() {
        return "Checks that the module jahia-sudo refuses the direct login of the root account";
    }

    @Override
    public CheckResult evaluate(JahiaFacts facts) {
        BundleState state = facts.bundleState(MODULE);
        if (state != BundleState.STARTED) {
            return CheckResult.warn(OPEN + ": the module " + MODULE + ", which can refuse this login, is not "
                    + (state == BundleState.ABSENT ? "installed" : "started") + ".",
                    "Install and start the module " + MODULE + ". " + FIX);
        }
        Optional<Boolean> denied = facts.rootDirectLoginDenied();
        if (denied.isEmpty()) {
            return CheckResult.unknown("This version of the module " + MODULE
                    + " does not tell whether it refuses the direct login of root.");
        }
        Optional<Map<String, String>> config = facts.configuration(PID);
        if (!denied.get()) {
            return open(config);
        }
        if (hasAllowedAddresses(config)) {
            return CheckResult.pass("The module " + MODULE + " refuses the direct login of root, except from the"
                    + " addresses of " + ALLOWED_IPS_KEY + ".");
        }
        return CheckResult.pass("The module " + MODULE + " refuses the direct login of root.");
    }

    /** @return true when no address at all can sign in as root: a second factor of root then protects nothing */
    static boolean refusedFromEveryAddress(JahiaFacts facts) {
        return facts.bundleState(MODULE) == BundleState.STARTED
                && facts.rootDirectLoginDenied().orElse(false)
                && !hasAllowedAddresses(facts.configuration(PID));
    }

    private static CheckResult open(Optional<Map<String, String>> config) {
        if (MODE_DENY.equalsIgnoreCase(Configs.value(config, MODE_KEY))) {
            return CheckResult.warn(OPEN + ": the module " + MODULE + " ignores rootLogin = deny.",
                    "Set enabled = true and add a rule that has root as its target in " + PID + ".cfg."
                            + " In a cluster, check also that the node hears the other nodes.");
        }
        return CheckResult.warn(OPEN + ".", FIX);
    }

    private static boolean hasAllowedAddresses(Optional<Map<String, String>> config) {
        return !Configs.value(config, ALLOWED_IPS_KEY).isEmpty();
    }
}
