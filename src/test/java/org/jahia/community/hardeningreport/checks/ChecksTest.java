package org.jahia.community.hardeningreport.checks;

import org.jahia.community.hardeningreport.FakeFacts;
import org.jahia.community.hardeningreport.facts.BundleState;
import org.jahia.community.hardeningreport.facts.SiteCsp;
import org.jahia.community.hardeningreport.facts.TokenStats;
import org.jahia.community.hardeningreport.model.CheckResult;
import org.jahia.community.hardeningreport.model.Severity;
import org.jahia.community.hardeningreport.model.Status;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

class ChecksTest {
    private static final String API_SECURITY = "org.jahia.bundles.api.security";
    private static final String CSRF_GLOBAL = "org.jahia.modules.jahiacsrfguard.global";
    private static final String KARAF_SHELL = "org.apache.karaf.shell";
    private static final String SUDO = "org.jahia.community.sudo";
    private static final String MFA = "org.jahia.modules.mfa.extensions";
    private static final String ALLOWED_IPS = "rootLogin.allowedIps";
    private static final String CLIENT_IP_HEADER = "rootLogin.clientIpHeader";
    private static final String TRUST_CONTAINER = "rootLogin.trustContainerAddress";
    private static final String PROXY_OVERWRITES_THE_HEADER = "use it only behind a reverse proxy that overwrites the header";

    private final FakeFacts facts = new FakeFacts();

    /** Each reader of the health check sees the message and the fix, so they hold no entry of an address list. */
    private static void assertShowsNoEntryOf(String addressList, CheckResult result) {
        String shown = result.getMessage() + " " + result.getRemediation();
        List<String> entries = Arrays.stream(addressList.split("[,\\s]+")).filter(entry -> !entry.isEmpty())
                .collect(Collectors.toList());

        assertThat(entries).isNotEmpty().allSatisfy(entry -> assertThat(shown).doesNotContain(entry));
    }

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
    void idsGivesTheIdOfEachCheckInTheOrderOfTheReport() {
        List<String> ids = Checks.ids();

        assertThat(ids).hasSize(14).startsWith("OperatingMode").endsWith("RootSecondFactor");
    }

    @Test
    void aCheckGivesTheIdSeverityAndDescriptionOfItsDeclaration() {
        HardeningCheck check = new OperatingModeCheck();

        assertThat(check.id()).isEqualTo("OperatingMode");
        assertThat(check.severity()).isEqualTo(Severity.HIGH);
        assertThat(check.description()).isEqualTo("Checks that Jahia does not run in development mode");
    }

    @Test
    void everyCheckHasASeverityAndADescriptionOfWhatItVerifies() {
        List<HardeningCheck> checks = Checks.all(List.of());

        assertThat(checks).hasSize(14).allSatisfy(check -> {
            assertThat(check.severity()).isNotNull();
            assertThat(check.description()).startsWith("Checks that ");
        });
    }

    @Test
    void theSeverityOfEachCheckIsTheDocumentedOne() {
        Map<String, Severity> severities = Checks.all(List.of()).stream()
                .collect(Collectors.toMap(HardeningCheck::id, HardeningCheck::severity));

        assertThat(severities).containsOnly(
                entry("OperatingMode", Severity.HIGH), entry("ApiSecurityProfile", Severity.HIGH),
                entry("CorsOrigins", Severity.HIGH), entry("CsrfGuard", Severity.HIGH),
                entry("GraphqlIntrospection", Severity.MEDIUM), entry("ContentSecurityPolicy", Severity.MEDIUM),
                entry("ApiTokenExpiry", Severity.MEDIUM), entry("SessionCookieHttpOnly", Severity.MEDIUM),
                entry("SessionCookieSecure", Severity.LOW), entry("ClusterOnlyModules", Severity.LOW),
                entry("RiskyModules", Severity.MEDIUM), entry("KarafSshConsole", Severity.LOW),
                entry("RootDirectLogin", Severity.LOW), entry("RootSecondFactor", Severity.LOW));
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
        assertThat(result.getMessage()).contains(API_SECURITY).doesNotContain("example.com");
        assertThat(result.getRemediation()).doesNotContain("example.com");
    }

    @Test
    void corsPassesOnNamedOrigins() {
        facts.config(API_SECURITY, "cors.allowed.origins", "localhost,https://*.example.com");

        CheckResult result = new CorsOriginsCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.PASS);
        assertThat(result.getMessage()).doesNotContain("example.com", "localhost");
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

    @ParameterizedTest
    @ValueSource(strings = {"off", "no", "0", "", "false # temporary", " true", "FALSE"})
    void csrfGuardFailsWhenItsSwitchHoldsAnythingButTrue(String value) {
        facts.config(CSRF_GLOBAL, "jahia.csrf-guard.enabled", value);

        CheckResult result = new CsrfGuardCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.FAIL);
        assertThat(result.getRemediation()).contains("jahia.csrf-guard.enabled=true");
    }

    @Test
    void csrfGuardFailsWhenTheOwaspLibraryIsSwitchedOff() {
        facts.config("org.owasp.csrfguard", "org.owasp.csrfguard.Enabled", "FALSE");

        assertThat(new CsrfGuardCheck().evaluate(facts).getStatus()).isEqualTo(Status.FAIL);
    }

    @ParameterizedTest
    @ValueSource(strings = {"off", "0", " true", "false # temporary"})
    void csrfGuardFailsWhenTheSwitchOfTheOwaspLibraryHoldsAnythingButTrue(String value) {
        facts.config("org.owasp.csrfguard", "org.owasp.csrfguard.Enabled", value);

        assertThat(new CsrfGuardCheck().evaluate(facts).getStatus()).isEqualTo(Status.FAIL);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  "})
    void csrfGuardPassesWhenTheSwitchOfTheOwaspLibraryIsBlankBecauseTheLibraryThenTakesItsDefault(String value) {
        facts.config("org.owasp.csrfguard", "org.owasp.csrfguard.Enabled", value);

        assertThat(new CsrfGuardCheck().evaluate(facts).getStatus()).isEqualTo(Status.PASS);
    }

    @Test
    void csrfGuardWarnsWhenCrossSiteWriteProtectionIsOff() {
        facts.config(CSRF_GLOBAL, "jahia.csrf-guard.crossSiteWriteProtection.enabled", "false");

        assertThat(new CsrfGuardCheck().evaluate(facts).getStatus()).isEqualTo(Status.WARN);
    }

    @ParameterizedTest
    @ValueSource(strings = {"off", "no", "", "false # temporary"})
    void csrfGuardWarnsWhenTheSwitchOfCrossSiteWriteProtectionHoldsAnythingButTrue(String value) {
        facts.config(CSRF_GLOBAL, "jahia.csrf-guard.crossSiteWriteProtection.enabled", value);

        assertThat(new CsrfGuardCheck().evaluate(facts).getStatus()).isEqualTo(Status.WARN);
    }

    @Test
    void csrfGuardPassesWhenEachSwitchIsTrueWhateverTheCase() {
        facts.config(CSRF_GLOBAL, "jahia.csrf-guard.enabled", "TRUE");
        facts.config(CSRF_GLOBAL, "jahia.csrf-guard.crossSiteWriteProtection.enabled", "True");
        facts.config("org.owasp.csrfguard", "org.owasp.csrfguard.Enabled", "true");

        assertThat(new CsrfGuardCheck().evaluate(facts).getStatus()).isEqualTo(Status.PASS);
    }

    @Test
    void csrfGuardPassesWhenAConfigurationHoldsNoSwitch() {
        facts.config(CSRF_GLOBAL, "jahia.csrf-guard.servletAlias", "/CsrfServlet");

        assertThat(new CsrfGuardCheck().evaluate(facts).getStatus()).isEqualTo(Status.PASS);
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
        facts.tokens = new TokenStats(2, false);

        CheckResult result = new ApiTokenExpiryCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.WARN);
        assertThat(result.getMessage()).startsWith("2 active tokens");
    }

    @Test
    void apiTokensSayWhenTheCountIsALowerBound() {
        facts.tokens = new TokenStats(1000, true);

        assertThat(new ApiTokenExpiryCheck().evaluate(facts).getMessage()).startsWith("At least 1000 active tokens");
    }

    @Test
    void apiTokensPassWhenNoActiveTokenIsWithoutExpiry() {
        facts.tokens = new TokenStats(0, false);

        assertThat(new ApiTokenExpiryCheck().evaluate(facts).getStatus()).isEqualTo(Status.PASS);
    }

    @Test
    void apiTokensDoNotPassWhenTheSearchStoppedAtItsLimitWithNoTokenWithoutExpiry() {
        facts.tokens = new TokenStats(0, true);

        CheckResult result = new ApiTokenExpiryCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.WARN);
        assertThat(result.getMessage()).contains("did not read every token");
        assertThat(result.getRemediation()).isNotEmpty();
    }

    @Test
    void apiTokensPassWhenTheModuleIsAbsent() {
        facts.bundles.remove("personal-api-tokens");
        facts.tokens = new TokenStats(2, false);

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
        facts.config(SUDO, ALLOWED_IPS, "10.0.0.0/8");

        CheckResult result = new RootDirectLoginCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.PASS);
        assertThat(result.getMessage()).contains("rootLogin.allowedIps");
        assertShowsNoEntryOf("10.0.0.0/8", result);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.0.0.0/0", "10.0.0.1, ::/0", "10.0.0.1 0.0.0.0/0", "192.168.1.7/00", "0.0.0.0/+0", "0.0.0.0/-0"})
    void rootDirectLoginWarnsWhenTheAllowedAddressesCoverEveryAddress(String allowedIps) {
        sudoStarted(true);
        facts.config(SUDO, ALLOWED_IPS, allowedIps);

        CheckResult result = new RootDirectLoginCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.WARN);
        assertThat(result.getMessage()).contains("rootLogin.allowedIps", "every address");
        assertThat(result.getRemediation()).contains("rootLogin.allowedIps");
        assertShowsNoEntryOf(allowedIps, result);
    }

    @Test
    void rootDirectLoginStillPassesWithSeveralNarrowBlocks() {
        sudoStarted(true);
        facts.config(SUDO, ALLOWED_IPS, "10.0.0.0/8, 192.168.1.10,, 2001:db8::/32 ");

        assertThat(new RootDirectLoginCheck().evaluate(facts).getStatus()).isEqualTo(Status.PASS);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.0.0.0/1, 128.0.0.0/1", "10.0.0.0/7", "10.0.0.1, 2001:db8::/15", "::/1"})
    void rootDirectLoginWarnsWhenAnAllowedBlockCoversAVeryLargeRange(String allowedIps) {
        sudoStarted(true);
        facts.config(SUDO, ALLOWED_IPS, allowedIps);

        CheckResult result = new RootDirectLoginCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.WARN);
        assertThat(result.getMessage()).contains(ALLOWED_IPS, "very large range of addresses", "/8", "/16")
                .doesNotContain("every address");
        assertThat(result.getRemediation()).contains(ALLOWED_IPS);
        assertShowsNoEntryOf(allowedIps, result);
    }

    @ParameterizedTest
    @ValueSource(strings = {"10.0.0.0/8", "2001:db8::/16", "10.0.0.0/x", "10.0.0.0/", "10.0.0.0/-1", "10.0.0.0/8/0"})
    void rootDirectLoginPassesWhenNoPrefixIsVeryShortOrWhenThePrefixIsNotANumber(String allowedIps) {
        sudoStarted(true);
        facts.config(SUDO, ALLOWED_IPS, allowedIps);

        assertThat(new RootDirectLoginCheck().evaluate(facts).getStatus()).isEqualTo(Status.PASS);
    }

    @Test
    void rootDirectLoginWarnsWhenTheSudoModuleReadsTheClientAddressFromANamedHeader() {
        sudoStarted(true);
        facts.config(SUDO, ALLOWED_IPS, "10.0.0.0/8");
        facts.config(SUDO, CLIENT_IP_HEADER, " X-Real-IP ");

        CheckResult result = new RootDirectLoginCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.WARN);
        assertThat(result.getMessage()).contains(CLIENT_IP_HEADER, ALLOWED_IPS).doesNotContain("X-Real-IP");
        assertThat(result.getRemediation()).contains(CLIENT_IP_HEADER, PROXY_OVERWRITES_THE_HEADER);
        assertShowsNoEntryOf("10.0.0.0/8", result);
    }

    @ParameterizedTest
    @ValueSource(strings = {"true", " TRUE "})
    void rootDirectLoginWarnsWhenTheSudoModuleTrustsTheAddressOfTheServletContainer(String trust) {
        sudoStarted(true);
        facts.config(SUDO, ALLOWED_IPS, "10.0.0.0/8");
        facts.config(SUDO, TRUST_CONTAINER, trust);

        CheckResult result = new RootDirectLoginCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.WARN);
        assertThat(result.getMessage()).contains(TRUST_CONTAINER, ALLOWED_IPS, "X-Forwarded-For");
        assertThat(result.getRemediation()).contains(TRUST_CONTAINER + "=false", PROXY_OVERWRITES_THE_HEADER);
        assertShowsNoEntryOf("10.0.0.0/8", result);
    }

    @ParameterizedTest
    @ValueSource(strings = {"false", "", "yes"})
    void rootDirectLoginPassesWhenTheSudoModuleReadsTheAddressOfThePeer(String trust) {
        sudoStarted(true);
        facts.config(SUDO, ALLOWED_IPS, "10.0.0.0/8");
        facts.config(SUDO, TRUST_CONTAINER, trust);
        facts.config(SUDO, CLIENT_IP_HEADER, " ");

        CheckResult result = new RootDirectLoginCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.PASS);
        assertThat(result.getMessage()).contains(ALLOWED_IPS);
    }

    @Test
    void rootDirectLoginIgnoresTheSourceOfTheClientAddressWhenNoAddressIsAllowed() {
        sudoStarted(true);
        facts.config(SUDO, CLIENT_IP_HEADER, "X-Real-IP");
        facts.config(SUDO, TRUST_CONTAINER, "true");

        assertThat(new RootDirectLoginCheck().evaluate(facts).getStatus()).isEqualTo(Status.PASS);
    }

    @Test
    void rootDirectLoginWarnsAboutAWideBlockBeforeTheSourceOfTheClientAddress() {
        sudoStarted(true);
        facts.config(SUDO, ALLOWED_IPS, "0.0.0.0/0");
        facts.config(SUDO, CLIENT_IP_HEADER, "X-Real-IP");

        CheckResult result = new RootDirectLoginCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.WARN);
        assertThat(result.getMessage()).contains("every address").doesNotContain(CLIENT_IP_HEADER);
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

    @ParameterizedTest
    @ValueSource(strings = {"webauthn", "WebAuthn", "WEBAUTHN"})
    void rootSecondFactorComparesTheFactorTypesWithoutTheLetterCaseAsTheMfaModulesDo(String enforcedFactors) {
        mfaStarted(enforcedFactors, "WebAuthn");

        CheckResult result = new RootSecondFactorCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.PASS);
        assertThat(result.getMessage()).contains("enforced second factor").doesNotContain("none of the enforced");
    }

    @Test
    void rootSecondFactorNamesTheAddressesThatPassTheLoginGate() {
        mfaStarted("totp", "totp");
        facts.config(MFA, "loginGate.ipWhitelist", "10.0.0.0/8");

        CheckResult result = new RootSecondFactorCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.PASS);
        assertThat(result.getMessage()).contains("loginGate.ipWhitelist");
        assertShowsNoEntryOf("10.0.0.0/8", result);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.0.0.0/0", "10.0.0.0/8, ::/0", "10.0.0.0/8 0.0.0.0/0"})
    void rootSecondFactorWarnsWhenTheAddressesThatPassTheLoginGateCoverEveryAddress(String whitelist) {
        mfaStarted("totp", "totp");
        facts.config(MFA, "loginGate.ipWhitelist", whitelist);

        CheckResult result = new RootSecondFactorCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.WARN);
        assertThat(result.getMessage()).contains("loginGate.ipWhitelist", "every address");
        assertThat(result.getRemediation()).contains("loginGate.ipWhitelist");
        assertShowsNoEntryOf(whitelist, result);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.0.0.0/+0", "0.0.0.0/-0"})
    void rootSecondFactorReadsThePrefixOfABlockAsTheMfaModulesDo(String whitelist) {
        mfaStarted("totp", "totp");
        facts.config(MFA, "loginGate.ipWhitelist", whitelist);

        CheckResult result = new RootSecondFactorCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.WARN);
        assertThat(result.getMessage()).contains("every address");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.0.0.0/1, 128.0.0.0/1", "10.0.0.0/7", "10.0.0.1, 2001:db8::/15"})
    void rootSecondFactorWarnsWhenABlockThatPassesTheLoginGateCoversAVeryLargeRange(String whitelist) {
        mfaStarted("totp", "totp");
        facts.config(MFA, "loginGate.ipWhitelist", whitelist);

        CheckResult result = new RootSecondFactorCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.WARN);
        assertThat(result.getMessage()).contains("loginGate.ipWhitelist", "very large range of addresses", "/8", "/16")
                .doesNotContain("every address");
        assertThat(result.getRemediation()).contains("loginGate.ipWhitelist");
        assertShowsNoEntryOf(whitelist, result);
    }

    @ParameterizedTest
    @ValueSource(strings = {"10.0.0.0/8", "2001:db8::/16", "10.0.0.0/x", "10.0.0.0/-1"})
    void rootSecondFactorPassesWhenNoPrefixIsVeryShortOrWhenThePrefixIsNotANumber(String whitelist) {
        mfaStarted("totp", "totp");
        facts.config(MFA, "loginGate.ipWhitelist", whitelist);

        assertThat(new RootSecondFactorCheck().evaluate(facts).getStatus()).isEqualTo(Status.PASS);
    }

    @Test
    void rootSecondFactorWarnsWhenTheLoginGateReadsTheClientAddressFromAHeader() {
        mfaStarted("totp", "totp");
        facts.config(MFA, "loginGate.ipWhitelist", "10.0.0.0/8");
        facts.config(MFA, "loginGate.trustForwardedFor", "true");

        CheckResult result = new RootSecondFactorCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.WARN);
        assertThat(result.getMessage()).contains("X-Forwarded-For", "loginGate.ipWhitelist");
        assertThat(result.getRemediation()).contains("loginGate.trustForwardedFor",
                "use it only behind a reverse proxy that overwrites the X-Forwarded-For header");
        assertShowsNoEntryOf("10.0.0.0/8", result);
    }

    @Test
    void rootSecondFactorKeepsItsNoteWhenTheLoginGateReadsTheSocketAddress() {
        mfaStarted("totp", "totp");
        facts.config(MFA, "loginGate.ipWhitelist", "10.0.0.0/8");
        facts.config(MFA, "loginGate.trustForwardedFor", "false");

        CheckResult result = new RootSecondFactorCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.PASS);
        assertThat(result.getMessage()).contains("loginGate.ipWhitelist");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " , ,"})
    void rootSecondFactorIgnoresTheHeaderSettingWhenNoAddressPassesTheLoginGate(String whitelist) {
        mfaStarted("totp", "totp");
        facts.config(MFA, "loginGate.ipWhitelist", whitelist);
        facts.config(MFA, "loginGate.trustForwardedFor", "true");

        CheckResult result = new RootSecondFactorCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.PASS);
        assertThat(result.getMessage()).doesNotContain("ipWhitelist");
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
        facts.config(SUDO, ALLOWED_IPS, "10.0.0.0/8");

        assertThat(new RootSecondFactorCheck().evaluate(facts).getStatus()).isEqualTo(Status.WARN);
    }

    @Test
    void rootSecondFactorStillCountsWhenTheSudoModuleReadsTheAllowedAddressFromAHeader() {
        sudoStarted(true);
        facts.config(SUDO, ALLOWED_IPS, "10.0.0.0/8");
        facts.config(SUDO, CLIENT_IP_HEADER, "X-Real-IP");

        assertThat(new RootDirectLoginCheck().evaluate(facts).getStatus()).isEqualTo(Status.WARN);
        assertThat(new RootSecondFactorCheck().evaluate(facts).getStatus()).isEqualTo(Status.WARN);
    }

    @Test
    void rootSecondFactorIsNotNeededWhenNoAddressIsAllowedWhateverTheSourceOfTheClientAddress() {
        sudoStarted(true);
        facts.config(SUDO, CLIENT_IP_HEADER, "X-Real-IP");
        facts.config(SUDO, TRUST_CONTAINER, "true");

        CheckResult result = new RootSecondFactorCheck().evaluate(facts);

        assertThat(result.getStatus()).isEqualTo(Status.PASS);
        assertThat(result.getMessage()).contains("cannot sign in directly");
    }
}
