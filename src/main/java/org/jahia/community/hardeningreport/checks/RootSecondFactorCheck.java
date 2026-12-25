package org.jahia.community.hardeningreport.checks;

import org.jahia.community.hardeningreport.facts.BundleState;
import org.jahia.community.hardeningreport.facts.JahiaFacts;
import org.jahia.community.hardeningreport.model.CheckResult;
import org.jahia.community.hardeningreport.model.Severity;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The second factor of the root account. The MFA modules ask for a factor at sign-in only when the factor is
 * enforced: without enforcement, the core login of Jahia accepts the password alone. So the check passes only
 * when root has set up a factor that is enforced.
 */
public final class RootSecondFactorCheck extends AbstractHardeningCheck {
    static final String PID = "org.jahia.modules.mfa.extensions";
    private static final String MODULE = "mfa-factors-extensions";
    private static final String FILE = PID + ".cfg";
    private static final String ENFORCED_KEY = "enforcedFactors";
    private static final String BASIC_AUTH_KEY = "loginGate.gateBasicAuth";
    private static final String WHITELIST_KEY = "loginGate.ipWhitelist";
    private static final String FORWARDED_KEY = "loginGate.trustForwardedFor";
    private static final String FORWARDED_HEADER = "X-Forwarded-For";
    private static final String NARROW_LIST_FIX = "List only trusted addresses in " + WHITELIST_KEY + " in " + FILE
            + ".";

    public RootSecondFactorCheck() {
        // LOW: a stock Jahia has no second factor, so the check warns on each one.
        super("RootSecondFactor", Severity.LOW,
                "Checks that the root account has a second factor that the MFA modules enforce");
    }

    @Override
    public CheckResult evaluate(JahiaFacts facts) {
        if (RootDirectLoginCheck.refusedFromEveryAddress(facts)) {
            return CheckResult.pass("The root account cannot sign in directly, so it needs no second factor.");
        }
        if (facts.bundleState(MODULE) != BundleState.STARTED) {
            return CheckResult.warn("The root account signs in with a password only: no started module asks for a"
                    + " second factor.",
                    "Install the MFA modules (" + MODULE + ", with mfa-factors-totp or mfa-factors-webauthn), set up"
                            + " a factor for root, then list this factor in " + ENFORCED_KEY + ". Or refuse the"
                            + " direct login of root with the module " + RootDirectLoginCheck.MODULE + ".");
        }
        Optional<Map<String, String>> config = facts.configuration(PID);
        List<String> enforced = Configs.list(Configs.value(config, ENFORCED_KEY)).stream()
                .map(factor -> factor.toLowerCase(Locale.ROOT)).collect(Collectors.toList());
        if (enforced.isEmpty()) {
            return CheckResult.warn("The root account can sign in with a password only: no second factor is enforced.",
                    "Set up a factor for root, then list this factor in " + ENFORCED_KEY + " in " + FILE + ".");
        }
        Optional<List<String>> factors = facts.rootSecondFactors();
        if (factors.isEmpty()) {
            return CheckResult.unknown("This version of the MFA modules does not tell which factors root has set up.");
        }
        return enforcedFor(config, enforced, factors.get());
    }

    private static CheckResult enforcedFor(Optional<Map<String, String>> config, List<String> enforced,
            List<String> rootFactors) {
        // The MFA modules compare the types of the factors without the letter case, so the check does too.
        List<String> usable = rootFactors.stream().map(factor -> factor.toLowerCase(Locale.ROOT))
                .filter(enforced::contains).collect(Collectors.toList());
        if (usable.isEmpty()) {
            return CheckResult.warn("The root account has set up none of the enforced second factors, so a person"
                    + " who has its password can still sign in.",
                    "Sign in as root and set up one of these factors: " + String.join(", ", enforced) + ".");
        }
        if (Configs.isFalse(config, BASIC_AUTH_KEY)) {
            return CheckResult.warn("A request with the password of root in an HTTP Basic header needs no second"
                    + " factor.", "Set " + BASIC_AUTH_KEY + "=true in " + FILE + ".");
        }
        List<String> whitelist = AddressLists.entries(config, WHITELIST_KEY);
        String message = "The root account has set up an enforced second factor: " + String.join(", ", usable) + ".";
        if (whitelist.isEmpty()) {
            return CheckResult.pass(message);
        }
        return withWhitelist(config, whitelist, message);
    }

    /** A client from an address of the list signs in with a password only, so the list must stay narrow. */
    private static CheckResult withWhitelist(Optional<Map<String, String>> config, List<String> whitelist,
            String message) {
        if (AddressLists.coverEveryAddress(whitelist)) {
            return CheckResult.warn(WHITELIST_KEY + " holds a block with the prefix /0, which covers every address,"
                    + " so no client needs a second factor.", NARROW_LIST_FIX);
        }
        if (AddressLists.coverVeryLargeRange(whitelist)) {
            return CheckResult.warn(WHITELIST_KEY + " holds " + AddressLists.VERY_SHORT_PREFIX + ", which covers a"
                    + " very large range of addresses: a client from this range needs no second factor.",
                    NARROW_LIST_FIX);
        }
        if (Configs.isTrue(config, FORWARDED_KEY)) {
            return CheckResult.warn("The MFA modules read the client address from the " + FORWARDED_HEADER
                    + " header. A client that sends this header with an address of " + WHITELIST_KEY
                    + " signs in with a password only, unless a reverse proxy overwrites the header.",
                    "Set " + FORWARDED_KEY + "=false in " + FILE + ", or use it only behind a reverse proxy that"
                            + " overwrites the " + FORWARDED_HEADER + " header.");
        }
        return CheckResult.pass(message + " A client from an address of " + WHITELIST_KEY
                + " still signs in with a password only.");
    }
}
