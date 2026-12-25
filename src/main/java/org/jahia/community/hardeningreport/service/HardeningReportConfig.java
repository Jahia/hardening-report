package org.jahia.community.hardeningreport.service;

import org.osgi.service.metatype.annotations.AttributeDefinition;
import org.osgi.service.metatype.annotations.ObjectClassDefinition;
import org.osgi.service.metatype.annotations.Option;

/** The settings of the hardening report, PID {@code org.jahia.community.hardeningreport}. */
@ObjectClassDefinition(name = "Hardening report",
        description = "Settings of the checks of the security configuration of Jahia.")
public @interface HardeningReportConfig {

    @AttributeDefinition(name = "Cache duration (seconds)",
            description = "How long the probes and the GraphQL report reuse a report before the checks run again. "
                    + "A report is reused for one second at least, also when the value is 0.",
            min = "0")
    long cacheTtl() default ReportSettings.DEFAULT_CACHE_TTL_SECONDS;

    @AttributeDefinition(name = "Highest probe health",
            description = "The highest health that the probes report. A RED probe makes the health check answer an "
                    + "error status, and a load balancer can then take every node out for a finding that a restart "
                    + "does not fix. The GraphQL report always gives the true status of each check.",
            options = {@Option(label = "GREEN", value = "GREEN"), @Option(label = "YELLOW", value = "YELLOW"),
                    @Option(label = "RED", value = "RED")})
    String maxHealth() default ReportSettings.DEFAULT_MAX_HEALTH;

    @AttributeDefinition(name = "Risky modules",
            description = "The modules that a production server must not run, as a comma-separated list of "
                    + "symbolic names.", required = false)
    String riskyModules() default ReportSettings.DEFAULT_RISKY_MODULES;

    @AttributeDefinition(name = "Disabled checks",
            description = "The checks to leave out, as a comma-separated list of check ids, such as "
                    + "KarafSshConsole. A disabled check has no probe. An id that is not a check id disables nothing, "
                    + "and the Jahia log names it.", required = false)
    String disabledChecks() default "";
}
