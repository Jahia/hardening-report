package org.jahia.community.hardeningreport.checks;

import org.jahia.community.hardeningreport.facts.BundleState;
import org.jahia.community.hardeningreport.facts.JahiaFacts;
import org.jahia.community.hardeningreport.facts.SiteCsp;
import org.jahia.community.hardeningreport.model.CheckResult;
import org.jahia.community.hardeningreport.model.Severity;

import java.util.List;
import java.util.stream.Collectors;

public final class ContentSecurityPolicyCheck implements HardeningCheck {
    private static final String MODULE = "content-security-policy";
    private static final int MAX_LISTED_SITES = 10;
    private static final String PROXY_NOTE = " Jahia does not see a policy that a reverse proxy adds.";

    @Override
    public String id() {
        return "ContentSecurityPolicy";
    }

    @Override
    public Severity severity() {
        return Severity.MEDIUM;
    }

    @Override
    public String description() {
        return "Checks that each site sends a Content Security Policy that the browser enforces";
    }

    @Override
    public CheckResult evaluate(JahiaFacts facts) {
        if (facts.bundleState(MODULE) != BundleState.STARTED) {
            return CheckResult.warn("The module " + MODULE + " is not started, so no site sends a policy from Jahia."
                    + PROXY_NOTE, "Start the module " + MODULE + ", then set a policy on each site.");
        }
        List<SiteCsp> sites = facts.siteCsps();
        List<SiteCsp> weak = sites.stream().filter(s -> !s.isEnforced()).collect(Collectors.toList());
        if (weak.isEmpty()) {
            return CheckResult.pass(sites.isEmpty() ? "There is no site to check."
                    : "Each of the " + sites.size() + " sites sends an enforced policy.");
        }
        String listed = weak.stream().limit(MAX_LISTED_SITES).map(ContentSecurityPolicyCheck::describe)
                .collect(Collectors.joining(", "));
        String more = weak.size() > MAX_LISTED_SITES ? ", and " + (weak.size() - MAX_LISTED_SITES) + " more" : "";
        return CheckResult.warn(weak.size() + " of " + sites.size() + " sites send no enforced policy: " + listed + more
                + "." + PROXY_NOTE, "Enable the module " + MODULE + " on the site, set its policy in the site "
                + "options, and switch report-only off once the policy is correct.");
    }

    private static String describe(SiteCsp site) {
        if (!site.isModuleEnabled()) {
            return site.getSiteKey() + " (module not enabled)";
        }
        return site.getSiteKey() + (site.isPolicySet() ? " (report-only)" : " (no policy)");
    }
}
