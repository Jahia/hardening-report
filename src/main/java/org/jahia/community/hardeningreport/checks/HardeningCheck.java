package org.jahia.community.hardeningreport.checks;

import org.jahia.community.hardeningreport.facts.JahiaFacts;
import org.jahia.community.hardeningreport.model.CheckResult;
import org.jahia.community.hardeningreport.model.Severity;

/** One check of the security configuration. A check writes nothing itself, and holds no state. */
public interface HardeningCheck {

    /** @return a unique name of letters only, which also names the probe: Hardening + id */
    String id();

    Severity severity();

    /** @return one sentence that says what the check verifies */
    String description();

    CheckResult evaluate(JahiaFacts facts);
}
