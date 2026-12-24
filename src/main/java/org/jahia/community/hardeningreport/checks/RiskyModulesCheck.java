package org.jahia.community.hardeningreport.checks;

import org.jahia.community.hardeningreport.facts.BundleState;
import org.jahia.community.hardeningreport.facts.JahiaFacts;
import org.jahia.community.hardeningreport.model.CheckResult;
import org.jahia.community.hardeningreport.model.Severity;

import java.util.List;
import java.util.stream.Collectors;

public final class RiskyModulesCheck implements HardeningCheck {
    private final List<String> modules;

    /** @param modules the symbolic names of the modules that a production server must not run */
    public RiskyModulesCheck(List<String> modules) {
        this.modules = List.copyOf(modules);
    }

    @Override
    public String id() {
        return "RiskyModules";
    }

    @Override
    public Severity severity() {
        return Severity.MEDIUM;
    }

    @Override
    public String description() {
        return "Checks that no module of the riskyModules setting is started, such as a Groovy console";
    }

    @Override
    public CheckResult evaluate(JahiaFacts facts) {
        List<String> started = modules.stream().filter(m -> facts.bundleState(m) == BundleState.STARTED)
                .collect(Collectors.toList());
        if (started.isEmpty()) {
            return CheckResult.pass("No module of the riskyModules setting is started.");
        }
        return CheckResult.warn("Started: " + String.join(", ", started) + ". Such a module lets an administrator "
                + "run code or change the server configuration from the web interface.",
                "Stop or uninstall the module on a production server, or remove it from the riskyModules setting "
                + "if you accept the risk.");
    }
}
