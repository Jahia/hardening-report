package org.jahia.community.hardeningreport.checks;

import org.jahia.community.hardeningreport.facts.JahiaFacts;
import org.jahia.community.hardeningreport.model.CheckResult;
import org.jahia.community.hardeningreport.model.Severity;

public final class SessionCookieHttpOnlyCheck implements HardeningCheck {

    @Override
    public String id() {
        return "SessionCookieHttpOnly";
    }

    @Override
    public Severity severity() {
        return Severity.MEDIUM;
    }

    @Override
    public String description() {
        return "Checks that the session cookie has the HttpOnly flag";
    }

    @Override
    public CheckResult evaluate(JahiaFacts facts) {
        if (!facts.sessionCookieHttpOnly()) {
            return CheckResult.fail("The session cookie has no HttpOnly flag, so a script of the page can read it.",
                    "Set <http-only>true</http-only> in the cookie-config of WEB-INF/web.xml, as Jahia ships it.");
        }
        return CheckResult.pass("The session cookie has the HttpOnly flag.");
    }
}
