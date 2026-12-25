package org.jahia.community.hardeningreport.checks;

import org.jahia.community.hardeningreport.facts.BundleState;
import org.jahia.community.hardeningreport.facts.JahiaFacts;
import org.jahia.community.hardeningreport.model.CheckResult;
import org.jahia.community.hardeningreport.model.Severity;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The direct login of the root account. Jahia always allows it: only the module jahia-sudo can refuse it, and
 * root is then reached through an elevation. The check asks the running module for the state that applies now,
 * because the module ignores {@code rootLogin = deny} while no rule has root as its target.
 */
public final class RootDirectLoginCheck extends AbstractHardeningCheck {
    static final String PID = "org.jahia.community.sudo";
    static final String MODULE = "jahia-sudo";
    private static final String FILE = PID + ".cfg";
    private static final String THE_MODULE = "The module " + MODULE;
    private static final String MODE_KEY = "rootLogin";
    private static final String MODE_DENY = "deny";
    private static final String ALLOWED_IPS_KEY = "rootLogin.allowedIps";
    private static final String CLIENT_IP_HEADER_KEY = "rootLogin.clientIpHeader";
    private static final String TRUST_CONTAINER_KEY = "rootLogin.trustContainerAddress";
    private static final String OPEN = "The root account can sign in directly";
    private static final String FIX = "Add a rule that has root as its target, then set rootLogin = deny, in "
            + FILE + ".";
    private static final String NARROW_LIST_FIX = "List only the addresses of the administrators in "
            + ALLOWED_IPS_KEY + " in " + FILE + ".";
    private static final String FORGED_ADDRESS = " A client that sends this header with an address of "
            + ALLOWED_IPS_KEY + " signs in as root directly, unless a reverse proxy overwrites the header.";
    private static final String BEHIND_PROXY_ONLY = ", or use it only behind a reverse proxy that overwrites the"
            + " header.";

    public RootDirectLoginCheck() {
        // LOW: a stock Jahia has no means to refuse this login, so the check warns on each one.
        super("RootDirectLogin", Severity.LOW,
                "Checks that the module jahia-sudo refuses the direct login of the root account");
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
        return Boolean.TRUE.equals(denied.get()) ? refused(config) : open(config);
    }

    /** @return true when no address at all can sign in as root: a second factor of root then protects nothing */
    static boolean refusedFromEveryAddress(JahiaFacts facts) {
        return facts.bundleState(MODULE) == BundleState.STARTED
                && facts.rootDirectLoginDenied().orElse(false)
                && AddressLists.entries(facts.configuration(PID), ALLOWED_IPS_KEY).isEmpty();
    }

    /** The module refuses the login, except from the addresses of its list, so the list must stay narrow. */
    private static CheckResult refused(Optional<Map<String, String>> config) {
        List<String> allowed = AddressLists.entries(config, ALLOWED_IPS_KEY);
        if (allowed.isEmpty()) {
            return CheckResult.pass(THE_MODULE + " refuses the direct login of root.");
        }
        if (AddressLists.coverEveryAddress(allowed)) {
            return CheckResult.warn(OPEN + ": " + ALLOWED_IPS_KEY + " holds a block with the prefix /0, which"
                    + " covers every address.", NARROW_LIST_FIX);
        }
        if (AddressLists.coverVeryLargeRange(allowed)) {
            return CheckResult.warn(OPEN + " from a very large range of addresses: " + ALLOWED_IPS_KEY + " holds "
                    + AddressLists.VERY_SHORT_PREFIX + ".", NARROW_LIST_FIX);
        }
        return fromAllowedAddresses(config);
    }

    /**
     * The list protects only when a client cannot choose the address that the module compares with it. The module
     * reads the address of the network peer by default. It reads a header when {@code rootLogin.clientIpHeader}
     * names one, and it accepts the address that the servlet container gives, which can come from a header, when
     * {@code rootLogin.trustContainerAddress} is true. A header name that the module cannot read allows no
     * address: the check still warns then, which is the safe reading.
     */
    private static CheckResult fromAllowedAddresses(Optional<Map<String, String>> config) {
        if (!Configs.value(config, CLIENT_IP_HEADER_KEY).isEmpty()) {
            return CheckResult.warn(THE_MODULE + " reads the client address from the header that "
                    + CLIENT_IP_HEADER_KEY + " names." + FORGED_ADDRESS,
                    "Remove " + CLIENT_IP_HEADER_KEY + " from " + FILE + BEHIND_PROXY_ONLY);
        }
        if (Configs.isTrue(config, TRUST_CONTAINER_KEY)) {
            return CheckResult.warn(THE_MODULE + " accepts the client address that the servlet container"
                    + " gives, because " + TRUST_CONTAINER_KEY + " is true. The container can read this address from"
                    + " a header such as X-Forwarded-For." + FORGED_ADDRESS,
                    "Set " + TRUST_CONTAINER_KEY + "=false in " + FILE + BEHIND_PROXY_ONLY);
        }
        return CheckResult.pass(THE_MODULE + " refuses the direct login of root, except from the"
                + " addresses of " + ALLOWED_IPS_KEY + ".");
    }

    private static CheckResult open(Optional<Map<String, String>> config) {
        if (MODE_DENY.equalsIgnoreCase(Configs.value(config, MODE_KEY))) {
            return CheckResult.warn(OPEN + ": the module " + MODULE + " ignores rootLogin = deny.",
                    "Set enabled = true and add a rule that has root as its target in " + FILE + "."
                            + " In a cluster, check also that the node hears the other nodes.");
        }
        return CheckResult.warn(OPEN + ".", FIX);
    }
}
