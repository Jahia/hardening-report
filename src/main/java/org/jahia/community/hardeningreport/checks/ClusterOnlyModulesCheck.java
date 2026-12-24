package org.jahia.community.hardeningreport.checks;

import org.jahia.community.hardeningreport.facts.BundleState;
import org.jahia.community.hardeningreport.facts.JahiaFacts;
import org.jahia.community.hardeningreport.model.CheckResult;
import org.jahia.community.hardeningreport.model.Severity;

import java.util.List;
import java.util.stream.Collectors;

public final class ClusterOnlyModulesCheck implements HardeningCheck {
    private static final List<String> MODULES = List.of("brute-force-login-protection", "distributed-sessions");

    @Override
    public String id() {
        return "ClusterOnlyModules";
    }

    @Override
    public Severity severity() {
        // LOW: a standalone server with these modules installed is a documented case, and it must not
        // turn the default health check YELLOW for good.
        return Severity.LOW;
    }

    @Override
    public String description() {
        return "Checks that the security modules that need cluster mode are started when they are installed";
    }

    @Override
    public CheckResult evaluate(JahiaFacts facts) {
        List<String> stopped = MODULES.stream().filter(m -> facts.bundleState(m) == BundleState.NOT_STARTED)
                .collect(Collectors.toList());
        if (stopped.isEmpty()) {
            return CheckResult.pass("No installed module that needs cluster mode is stopped.");
        }
        String names = String.join(" and ", stopped);
        if (facts.clusterActivated()) {
            return CheckResult.warn("Installed but not started: " + names + ". Cluster mode is on.",
                    "Start the module, and read the Jahia log if the start fails.");
        }
        return CheckResult.warn("Installed but not started: " + names + ". These modules need cluster mode, which is off, "
                + "so they give no protection.", "Set cluster.activated=true in jahia.node.properties, or "
                + "CLUSTER_ENABLED=true in the Jahia Docker image, then restart Jahia. One node is enough.");
    }
}
