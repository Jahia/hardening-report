package org.jahia.community.hardeningreport.checks;

import org.jahia.community.hardeningreport.facts.JahiaFacts;
import org.jahia.community.hardeningreport.model.CheckResult;
import org.jahia.community.hardeningreport.model.Severity;

public final class OperatingModeCheck implements HardeningCheck {

    @Override
    public String id() {
        return "OperatingMode";
    }

    @Override
    public Severity severity() {
        return Severity.HIGH;
    }

    @Override
    public String description() {
        return "Checks that Jahia does not run in development mode";
    }

    @Override
    public CheckResult evaluate(JahiaFacts facts) {
        String mode = facts.operatingMode();
        if ("development".equalsIgnoreCase(mode)) {
            return CheckResult.fail("The operating mode is development. Jahia then shows detailed errors and enables "
                    + "development tools.", "Set operatingMode=production in jahia.properties, or "
                    + "OPERATING_MODE=production in the Jahia Docker image, then restart Jahia.");
        }
        return CheckResult.pass("The operating mode is " + mode + ".");
    }
}
