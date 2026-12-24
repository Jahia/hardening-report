package org.jahia.community.hardeningreport.facts;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What the checks read from the running Jahia. Every method only reads. A method may throw a
 * {@link FactsException} when its source is unreadable: the check that called it then reports UNKNOWN.
 */
public interface JahiaFacts {

    /** @return the operatingMode of jahia.properties, such as development or production */
    String operatingMode();

    boolean clusterActivated();

    /** @return the properties of the OSGi configuration with this PID, empty when there is none */
    Optional<Map<String, String>> configuration(String pid);

    BundleState bundleState(String symbolicName);

    /** @return whether GraphQL checks a permission before introspection, empty when this Jahia cannot tell */
    Optional<Boolean> introspectionCheckEnabled();

    /** @return the HttpOnly setting of the session cookie in the web application */
    boolean sessionCookieHttpOnly();

    /** @return true when the web application forces the Secure flag of the session cookie on every request */
    boolean sessionCookieSecureForced();

    /** @return the Content Security Policy settings of each site, the system site excluded */
    List<SiteCsp> siteCsps();

    TokenStats tokenStats();

    /**
     * @return whether the module jahia-sudo refuses the direct login of root now, empty when no started
     *         jahia-sudo can tell
     */
    Optional<Boolean> rootDirectLoginDenied();

    /**
     * @return the types of the second factors that the root account has set up, such as totp, empty when no
     *         started MFA module can tell
     */
    Optional<List<String>> rootSecondFactors();
}
