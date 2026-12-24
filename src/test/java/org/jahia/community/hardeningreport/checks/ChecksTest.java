package org.jahia.community.hardeningreport.checks;

import org.jahia.community.hardeningreport.FakeFacts;
import org.jahia.community.hardeningreport.facts.BundleState;
import org.jahia.community.hardeningreport.facts.SiteCsp;
import org.jahia.community.hardeningreport.facts.TokenStats;
import org.jahia.community.hardeningreport.model.CheckResult;
import org.jahia.community.hardeningreport.model.Severity;
import org.jahia.community.hardeningreport.model.Status;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class ChecksTest {
    private static final String API_SECURITY = "org.jahia.bundles.api.security";
    private static final String CSRF_GLOBAL = "org.jahia.modules.jahiacsrfguard.global";
    private static final String KARAF_SHELL = "org.apache.karaf.shell";
    private static final String SUDO = "org.jahia.community.sudo";
    private static final String MFA = "org.jahia.modules.mfa.extensions";

    private final FakeFacts facts = new FakeFacts();

    @Test
    void everyCheckPassesOrIsLowOnTheSecureDefaults() {
        facts.config(KARAF_SHELL, "sshHost", "127.0.0.1");
        facts.secureForced = true;
        facts.bundles.put("jahia-sudo", BundleState.STARTED);
        facts.rootLoginDenied = Optional.of(true);

        List<Status> statuses = Checks.all(List.of("extended-groovy-console")).stream()
                .map(c -> c.evaluate(facts).getStatus()).collect(Collectors.toList());

        assertThat(statuses).containsOnly(Status.PASS);
    }

    @Test
    void checkIdsAreUniqueAndSafeAsProbeNames() {
        List<String> ids = Checks.all(List.of()).stream().map(HardeningCheck::id).collect(Collectors.toList());

        assertThat(ids).doesNotHaveDuplicates().allMatch(id -> id.matches("[A-Za-z]+"));
    }

    @Test
    void operatingModeFailsInDevelopment() {
        facts.operatingMode = "Development";

        CheckResult result = new OperatingModeCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.FAIL);
        assertThat(result.getRemediation()).contains("operatingMode=production");
    }

    @Test
    void operatingModePassesForADistantPublicationServer() {
        facts.operatingMode = "distantPublicationServer";

        assertThat(new OperatingModeCheck().evaluate(facts).getStatus()).isEqualTo(Status.PASS);
    }

    @Test
    void introspectionFailsWhenThePermissionCheckIsOff() {
        facts.introspectionCheck = Optional.of(false);

        assertThat(new GraphqlIntrospectionCheck().evaluate(facts).getStatus()).isEqualTo(Status.FAIL);
    }

    @Test
    void introspectionIsUnknownWhenJahiaCannotTell() {
        facts.introspectionCheck = Optional.empty();

        assertThat(new GraphqlIntrospectionCheck().evaluate(facts).getStatus()).isEqualTo(Status.UNKNOWN);
    }

    @Test
    void corsFailsOnAWildcardOriginOfTheApiSecurityConfiguration() {
        facts.config(API_SECURITY, "cors.allowed.origins", "https://www.example.com, *");

        CheckResult result = new CorsOriginsCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.FAIL);
        assertThat(result.getMessage()).contains(API_SECURITY);
    }

    @Test
    void corsPassesOnNamedOrigins() {
        facts.config(API_SECURITY, "cors.allowed.origins", "localhost,https://*.example.com");

        assertThat(new CorsOriginsCheck().evaluate(facts).getStatus()).isEqualTo(Status.PASS);
    }

    @Test
    void csrfGuardFailsWhenTheModuleIsNotStarted() {
        facts.bundles.put("jahia-csrf-guard", BundleState.NOT_STARTED);

        assertThat(new CsrfGuardCheck().evaluate(facts).getStatus()).isEqualTo(Status.FAIL);
    }

    @Test
    void csrfGuardFailsWhenItIsSwitchedOff() {
        facts.config(CSRF_GLOBAL, "jahia.csrf-guard.enabled", "false");

        assertThat(new CsrfGuardCheck().evaluate(facts).getStatus()).isEqualTo(Status.FAIL);
    }

    @Test
    void csrfGuardFailsWhenTheOwaspLibraryIsSwitchedOff() {
        facts.config("org.owasp.csrfguard", "org.owasp.csrfguard.Enabled", "FALSE");

        assertThat(new CsrfGuardCheck().evaluate(facts).getStatus()).isEqualTo(Status.FAIL);
    }

    @Test
    void csrfGuardWarnsWhenCrossSiteWriteProtectionIsOff() {
        facts.config(CSRF_GLOBAL, "jahia.csrf-guard.crossSiteWriteProtection.enabled", "false");

        assertThat(new CsrfGuardCheck().evaluate(facts).getStatus()).isEqualTo(Status.WARN);
    }

    @Test
    void apiSecurityProfileFailsOnOpen() {
        facts.config(API_SECURITY, "security.profile", "open");

        assertThat(new ApiSecurityProfileCheck().evaluate(facts).getStatus()).isEqualTo(Status.FAIL);
    }

    @Test
    void apiSecurityProfileWarnsOnCompatOffAndLegacyMode() {
        assertThat(new ApiSecurityProfileCheck().evaluate(new FakeFacts().config(API_SECURITY, "security.profile", "compat"))
                .getStatus()).isEqualTo(Status.WARN);
        assertThat(new ApiSecurityProfileCheck().evaluate(new FakeFacts().config(API_SECURITY, "security.profile", "off"))
                .getStatus()).isEqualTo(Status.WARN);
        assertThat(new ApiSecurityProfileCheck().evaluate(new FakeFacts().config(API_SECURITY, "security.legacyMode", "true"))
                .getStatus()).isEqualTo(Status.WARN);
    }

    @Test
    void contentSecurityPolicyWarnsAndNamesTheSitesWithoutAnEnforcedPolicy() {
        facts.sites.add(new SiteCsp("good", true, true, false));
        facts.sites.add(new SiteCsp("nopolicy", true, false, false));
        facts.sites.add(new SiteCsp("reportonly", true, true, true));
        facts.sites.add(new SiteCsp("nomodule", false, false, false));

        CheckResult result = new ContentSecurityPolicyCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.WARN);
        assertThat(result.getMessage()).contains("3 of 4", "nopolicy", "reportonly", "nomodule").doesNotContain("good,");
        assertThat(result.getMessage()).contains("reverse proxy");
    }

    @Test
    void contentSecurityPolicyListsAtMostTenSites() {
        for (int i = 0; i < 12; i++) {
            facts.sites.add(new SiteCsp("site" + i, false, false, false));
        }

        assertThat(new ContentSecurityPolicyCheck().evaluate(facts).getMessage()).contains("site9").doesNotContain("site10")
                .contains("and 2 more");
    }

    @Test
    void contentSecurityPolicyWarnsWhenTheModuleIsNotStarted() {
        facts.bundles.remove("content-security-policy");

        assertThat(new ContentSecurityPolicyCheck().evaluate(facts).getStatus()).isEqualTo(Status.WARN);
    }

    @Test
    void apiTokensWarnOnTokensWithoutExpiry() {
        facts.tokens = new TokenStats(5, 2, false);

        CheckResult result = new ApiTokenExpiryCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.WARN);
        assertThat(result.getMessage()).contains("2 of 5");
    }

    @Test
    void apiTokensSayWhenTheCountIsALowerBound() {
        facts.tokens = new TokenStats(1000, 1, true);

        assertThat(new ApiTokenExpiryCheck().evaluate(facts).getMessage()).startsWith("At least 1 of 1000");
    }

    @Test
    void apiTokensPassWhenTheModuleIsAbsent() {
        facts.bundles.remove("personal-api-tokens");
        facts.tokens = new TokenStats(5, 2, false);

        assertThat(new ApiTokenExpiryCheck().evaluate(facts).getStatus()).isEqualTo(Status.PASS);
    }

    @Test
    void clusterOnlyModulesWarnWhenInstalledButNotStartedWithoutCluster() {
        facts.bundles.put("brute-force-login-protection", BundleState.NOT_STARTED);
        facts.bundles.put("distributed-sessions", BundleState.STARTED);

        CheckResult result = new ClusterOnlyModulesCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.WARN);
        assertThat(result.getMessage()).contains("brute-force-login-protection").doesNotContain("distributed-sessions");
        assertThat(result.getRemediation()).contains("cluster.activated=true");
    }

    @Test
    void clusterOnlyModulesStayBelowTheDefaultThresholdOfTheHealthCheck() {
        assertThat(new ClusterOnlyModulesCheck().severity()).isEqualTo(Severity.LOW);
    }

    @Test
    void clusterOnlyModulesPassWhenAbsent() {
        assertThat(new ClusterOnlyModulesCheck().evaluate(facts).getStatus()).isEqualTo(Status.PASS);
    }

    @Test
    void karafSshConsoleWarnsWhenItListensOnEveryInterface() {
        facts.config(KARAF_SHELL, "sshHost", "0.0.0.0").config(KARAF_SHELL, "sshPort", "8101");

        CheckResult result = new KarafSshConsoleCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.WARN);
        assertThat(result.getMessage()).contains("0.0.0.0:8101", "firewall");
    }

    @Test
    void karafSshConsoleIsUnknownWithoutItsConfiguration() {
        assertThat(new KarafSshConsoleCheck().evaluate(facts).getStatus()).isEqualTo(Status.UNKNOWN);
    }

    @Test
    void sessionCookieHttpOnlyFailsWhenTheFlagIsOff() {
        facts.httpOnly = false;

        assertThat(new SessionCookieHttpOnlyCheck().evaluate(facts).getStatus()).isEqualTo(Status.FAIL);
    }

    @Test
    void sessionCookieSecureWarnsAndNamesTheProxyCaseWhenTheFlagIsNotForced() {
        CheckResult result = new SessionCookieSecureCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.WARN);
        assertThat(result.getMessage()).contains("X-Forwarded-Proto");
    }

    @Test
    void riskyModulesWarnOnAStartedModuleOfTheList() {
        facts.bundles.put("extended-groovy-console", BundleState.STARTED);
        facts.bundles.put("osgi-configurations-manager", BundleState.NOT_STARTED);

        CheckResult result = new RiskyModulesCheck(List.of("extended-groovy-console", "osgi-configurations-manager"))
                .evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.WARN);
        assertThat(result.getMessage()).contains("extended-groovy-console").doesNotContain("osgi-configurations-manager");
    }

    // RootDirectLogin

    private void sudoStarted(boolean denied) {
        facts.bundles.put("jahia-sudo", BundleState.STARTED);
        facts.rootLoginDenied = Optional.of(denied);
    }

    @Test
    void rootDirectLoginWarnsAtLowSeverityWithoutTheSudoModule() {
        RootDirectLoginCheck check = new RootDirectLoginCheck();

        CheckResult result = check.evaluate(facts);

        assertThat(check.severity()).isEqualTo(Severity.LOW);
        assertThat(result.getStatus()).isEqualTo(Status.WARN);
        assertThat(result.getMessage()).contains("jahia-sudo", "not installed");
        assertThat(result.getRemediation()).contains("rootLogin = deny");
    }

    @Test
    void rootDirectLoginWarnsWhenTheSudoModuleIsNotStarted() {
        facts.bundles.put("jahia-sudo", BundleState.NOT_STARTED);
        facts.rootLoginDenied = Optional.of(true);

        CheckResult result = new RootDirectLoginCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.WARN);
        assertThat(result.getMessage()).contains("not started");
    }

    @Test
    void rootDirectLoginWarnsWhenTheSudoModuleAllowsIt() {
        sudoStarted(false);
        facts.config(SUDO, "rootLogin", "allow");

        CheckResult result = new RootDirectLoginCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.WARN);
        assertThat(result.getMessage()).doesNotContain("ignores");
    }

    @Test
    void rootDirectLoginSaysWhenTheSudoModuleIgnoresDeny() {
        sudoStarted(false);
        facts.config(SUDO, "rootLogin", "Deny");

        CheckResult result = new RootDirectLoginCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.WARN);
        assertThat(result.getMessage()).contains("ignores rootLogin = deny");
        assertThat(result.getRemediation()).contains("rule");
    }

    @Test
    void rootDirectLoginPassesWhenTheSudoModuleRefusesIt() {
        sudoStarted(true);
        facts.config(SUDO, "rootLogin", "deny");

        CheckResult result = new RootDirectLoginCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.PASS);
        assertThat(result.getMessage()).doesNotContain("allowedIps");
    }

    @Test
    void rootDirectLoginNamesTheAllowedAddressesWhenItPasses() {
        sudoStarted(true);
        facts.config(SUDO, "rootLogin.allowedIps", "10.0.0.0/8");

        CheckResult result = new RootDirectLoginCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.PASS);
        assertThat(result.getMessage()).contains("rootLogin.allowedIps");
    }

    @Test
    void rootDirectLoginIsUnknownWhenTheSudoModuleCannotTell() {
        facts.bundles.put("jahia-sudo", BundleState.STARTED);

        assertThat(new RootDirectLoginCheck().evaluate(facts).getStatus()).isEqualTo(Status.UNKNOWN);
    }

    // RootSecondFactor

    private void mfaStarted(String enforcedFactors, String... rootFactors) {
        facts.bundles.put("mfa-factors-extensions", BundleState.STARTED);
        facts.config(MFA, "enforcedFactors", enforcedFactors);
        facts.rootFactors = Optional.of(List.of(rootFactors));
    }

    @Test
    void rootSecondFactorWarnsAtLowSeverityWithoutTheMfaModules() {
        RootSecondFactorCheck check = new RootSecondFactorCheck();

        CheckResult result = check.evaluate(facts);

        assertThat(check.severity()).isEqualTo(Severity.LOW);
        assertThat(result.getStatus()).isEqualTo(Status.WARN);
        assertThat(result.getMessage()).contains("password only");
        assertThat(result.getRemediation()).contains("mfa-factors-extensions", "jahia-sudo");
    }

    @Test
    void rootSecondFactorWarnsWhenNoFactorIsEnforced() {
        mfaStarted("", "totp");

        CheckResult result = new RootSecondFactorCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.WARN);
        assertThat(result.getMessage()).contains("no second factor is enforced");
        assertThat(result.getRemediation()).contains("enforcedFactors");
    }

    @Test
    void rootSecondFactorWarnsWhenRootHasNoneOfTheEnforcedFactors() {
        mfaStarted("totp", "webauthn");

        CheckResult result = new RootSecondFactorCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.WARN);
        assertThat(result.getMessage()).contains("none of the enforced");
        assertThat(result.getRemediation()).contains("totp");
    }

    @Test
    void rootSecondFactorPassesWhenRootHasAnEnforcedFactor() {
        mfaStarted(" TOTP , webauthn", "totp");

        CheckResult result = new RootSecondFactorCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.PASS);
        assertThat(result.getMessage()).contains("totp").doesNotContain("ipWhitelist");
    }

    @Test
    void rootSecondFactorNamesTheAddressesThatPassTheLoginGate() {
        mfaStarted("totp", "totp");
        facts.config(MFA, "loginGate.ipWhitelist", "10.0.0.0/8");

        CheckResult result = new RootSecondFactorCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.PASS);
        assertThat(result.getMessage()).contains("loginGate.ipWhitelist");
    }

    @Test
    void rootSecondFactorWarnsWhenABasicHeaderPassesTheLoginGate() {
        mfaStarted("totp", "totp");
        facts.config(MFA, "loginGate.gateBasicAuth", "false");

        CheckResult result = new RootSecondFactorCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.WARN);
        assertThat(result.getRemediation()).contains("loginGate.gateBasicAuth=true");
    }

    @Test
    void rootSecondFactorIsUnknownWhenTheMfaModulesCannotTell() {
        mfaStarted("totp");
        facts.rootFactors = Optional.empty();

        assertThat(new RootSecondFactorCheck().evaluate(facts).getStatus()).isEqualTo(Status.UNKNOWN);
    }

    @Test
    void rootSecondFactorPassesWhenRootCannotSignInDirectly() {
        sudoStarted(true);

        CheckResult result = new RootSecondFactorCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.PASS);
        assertThat(result.getMessage()).contains("cannot sign in directly");
    }

    @Test
    void rootSecondFactorStillCountsWhenRootSignsInFromAllowedAddresses() {
        sudoStarted(true);
        facts.config(SUDO, "rootLogin.allowedIps", "10.0.0.0/8");

        assertThat(new RootSecondFactorCheck().evaluate(facts).getStatus()).isEqualTo(Status.WARN);
    }
}
