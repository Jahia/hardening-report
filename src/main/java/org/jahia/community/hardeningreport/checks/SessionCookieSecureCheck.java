package org.jahia.community.hardeningreport.checks;

import org.jahia.community.hardeningreport.facts.JahiaFacts;
import org.jahia.community.hardeningreport.model.CheckResult;
import org.jahia.community.hardeningreport.model.Severity;

public final class SessionCookieSecureCheck implements HardeningCheck {

    @Override
    public String id() {
        return "SessionCookieSecure";
    }

    @Override
    public Severity severity() {
        return Severity.LOW;
    }

    @Override
    public String description() {
        return "Checks that the web application forces the Secure flag of the session cookie";
    }

    @Override
    public CheckResult evaluate(JahiaFacts facts) {
        if (facts.sessionCookieSecureForced()) {
            return CheckResult.pass("The web application forces the Secure flag of the session cookie.");
        }
        return CheckResult.warn("The web application does not force the Secure flag of the session cookie. Tomcat "
                + "still adds the flag to each request that it sees as HTTPS, which includes a request that a reverse "
                + "proxy forwards with X-Forwarded-Proto: https. The flag is missing only when the proxy does not send "
                + "that header.", "Check that the Set-Cookie header of the public site has the Secure flag. If not, "
                + "make the proxy send X-Forwarded-Proto, or set <secure>true</secure> in the cookie-config of "
                + "WEB-INF/web.xml.");
    }
}
