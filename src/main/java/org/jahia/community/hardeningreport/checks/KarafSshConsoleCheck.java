package org.jahia.community.hardeningreport.checks;

import org.jahia.community.hardeningreport.facts.JahiaFacts;
import org.jahia.community.hardeningreport.model.CheckResult;
import org.jahia.community.hardeningreport.model.Severity;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class KarafSshConsoleCheck implements HardeningCheck {
    private static final String PID = "org.apache.karaf.shell";
    private static final Set<String> LOOPBACK = Set.of("127.0.0.1", "localhost", "::1");

    @Override
    public String id() {
        return "KarafSshConsole";
    }

    @Override
    public Severity severity() {
        return Severity.LOW;
    }

    @Override
    public String description() {
        return "Checks that the Karaf SSH console listens on the loopback interface only";
    }

    @Override
    public CheckResult evaluate(JahiaFacts facts) {
        Optional<Map<String, String>> config = facts.configuration(PID);
        String host = Configs.value(config, "sshHost");
        if (host.isEmpty()) {
            return CheckResult.unknown("The configuration " + PID + " gives no sshHost.");
        }
        if (LOOPBACK.contains(host)) {
            return CheckResult.pass("The Karaf SSH console listens on " + host + " only.");
        }
        return CheckResult.warn("The Karaf SSH console listens on " + host + ":" + Configs.value(config, "sshPort")
                + ". Jahia does not see a firewall or a container network that blocks the port.",
                "Set sshHost=127.0.0.1 in " + PID + ".cfg, or check that only administrators can reach the port.");
    }
}
