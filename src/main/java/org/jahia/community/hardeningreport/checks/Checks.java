package org.jahia.community.hardeningreport.checks;

import java.util.List;
import java.util.stream.Collectors;

/** The list of the checks, in the order of the report. */
public final class Checks {

    private Checks() {
    }

    /** @return the id of each check, in the order of the report */
    public static List<String> ids() {
        return all(List.of()).stream().map(HardeningCheck::id).collect(Collectors.toUnmodifiableList());
    }

    /** @param riskyModules the modules that {@link RiskyModulesCheck} looks for */
    public static List<HardeningCheck> all(List<String> riskyModules) {
        return List.of(
                new OperatingModeCheck(),
                new ApiSecurityProfileCheck(),
                new CorsOriginsCheck(),
                new CsrfGuardCheck(),
                new GraphqlIntrospectionCheck(),
                new ContentSecurityPolicyCheck(),
                new ApiTokenExpiryCheck(),
                new SessionCookieHttpOnlyCheck(),
                new SessionCookieSecureCheck(),
                new ClusterOnlyModulesCheck(),
                new RiskyModulesCheck(riskyModules),
                new KarafSshConsoleCheck(),
                new RootDirectLoginCheck(),
                new RootSecondFactorCheck());
    }
}
