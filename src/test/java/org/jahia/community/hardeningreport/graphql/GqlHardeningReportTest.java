package org.jahia.community.hardeningreport.graphql;

import org.jahia.community.hardeningreport.model.CheckOutcome;
import org.jahia.community.hardeningreport.model.CheckResult;
import org.jahia.community.hardeningreport.model.HardeningReport;
import org.jahia.community.hardeningreport.model.Severity;
import org.jahia.community.hardeningreport.service.ReportSettings;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class GqlHardeningReportTest {
    private static final ReportSettings DEFAULTS = ReportSettings.from(Map.of());
    private static final HardeningReport EMPTY_REPORT = new HardeningReport(Instant.parse("2026-12-23T10:00:00Z"), List.of());

    @Test
    void reportGivesItsTimeAndOneEntryPerCheckWithTheTrueStatus() {
        HardeningReport report = new HardeningReport(Instant.parse("2026-12-23T10:00:00Z"), List.of(
                new CheckOutcome("OperatingMode", Severity.HIGH, "Checks the mode", CheckResult.fail("Bad.", "Do this.")),
                new CheckOutcome("CsrfGuard", Severity.HIGH, "Checks CSRF", CheckResult.pass("Good."))));

        GqlHardeningReport gql = new GqlHardeningReport(() -> report, DEFAULTS);

        assertThat(gql.getCheckedAt()).isEqualTo("2026-12-23T10:00:00Z");
        assertThat(gql.getChecks()).hasSize(2);
        GqlHardeningCheck first = gql.getChecks().get(0);
        assertThat(first.getId()).isEqualTo("OperatingMode");
        assertThat(first.getProbe()).isEqualTo("HardeningOperatingMode");
        assertThat(first.getSeverity()).isEqualTo("HIGH");
        assertThat(first.getStatus()).isEqualTo("FAIL");
        assertThat(first.getDescription()).isEqualTo("Checks the mode");
        assertThat(first.getMessage()).isEqualTo("Bad.");
        assertThat(first.getRemediation()).isEqualTo("Do this.");
        assertThat(gql.getChecks().get(1).getRemediation()).isEmpty();
    }

    @Test
    void aCheckThatFailedToRunHasTheStatusErrorAndAFix() {
        HardeningReport report = new HardeningReport(Instant.parse("2026-12-23T10:00:00Z"), List.of(
                new CheckOutcome("CsrfGuard", Severity.HIGH, "Checks CSRF", CheckResult.error("Did not run.", "Read the log."))));

        GqlHardeningCheck check = new GqlHardeningReport(() -> report, DEFAULTS).getChecks().get(0);

        assertThat(check.getStatus()).isEqualTo("ERROR");
        assertThat(check.getMessage()).isEqualTo("Did not run.");
        assertThat(check.getRemediation()).isEqualTo("Read the log.");
    }

    @Test
    void theSettingsGiveEachValueOfTheConfiguration() {
        ReportSettings settings = ReportSettings.from(Map.of("cacheTtl", "60", "maxHealth", "red",
                "riskyModules", "a, b", "disabledChecks", "RiskyModules,KarafSshConsole"));

        GqlHardeningSettings gql = new GqlHardeningReport(() -> EMPTY_REPORT, settings).getSettings();

        assertThat(gql.getCacheTtl()).isEqualTo(60L);
        assertThat(gql.getMaxHealth()).isEqualTo("RED");
        assertThat(gql.getRiskyModules()).containsExactly("a", "b");
        assertThat(gql.getDisabledChecks()).containsExactly("KarafSshConsole", "RiskyModules");
        assertThat(gql.getUnknownCheckIds()).isEmpty();
    }

    @Test
    void theSettingsListEveryCheckOfTheModuleAndSayWhichOnesRun() {
        ReportSettings settings = ReportSettings.from(Map.of("disabledChecks", "KarafSshConsole"));

        List<GqlHardeningCheckSetting> checks = new GqlHardeningReport(() -> EMPTY_REPORT, settings).getSettings().getChecks();

        assertThat(checks).hasSize(14);
        assertThat(checks.stream().filter(check -> !check.isEnabled()).map(GqlHardeningCheckSetting::getId)
                .collect(Collectors.toList())).containsExactly("KarafSshConsole");
        GqlHardeningCheckSetting first = checks.get(0);
        assertThat(first.getId()).isEqualTo("OperatingMode");
        assertThat(first.getSeverity()).isIn("LOW", "MEDIUM", "HIGH", "CRITICAL");
        assertThat(first.getDescription()).isNotBlank();
        assertThat(first.isEnabled()).isTrue();
    }

    @Test
    void theSettingsNameTheDisabledIdsThatAreNoCheckIds() {
        ReportSettings settings = ReportSettings.from(Map.of("disabledChecks", "karafsshconsole,NoSuchCheck,CsrfGuard"));

        GqlHardeningSettings gql = new GqlHardeningReport(() -> EMPTY_REPORT, settings).getSettings();

        assertThat(gql.getUnknownCheckIds()).containsExactly("NoSuchCheck", "karafsshconsole");
        assertThat(gql.getDisabledChecks()).containsExactly("CsrfGuard", "NoSuchCheck", "karafsshconsole");
    }

    @Test
    void aReadingOfTheSettingsDoesNotRunTheChecks() {
        AtomicInteger runs = new AtomicInteger();

        new GqlHardeningReport(() -> {
            runs.incrementAndGet();
            return EMPTY_REPORT;
        }, DEFAULTS).getSettings().getChecks();

        assertThat(runs).hasValue(0);
    }

    @Test
    void theFieldsOfOneAnswerShareOneReport() {
        AtomicInteger runs = new AtomicInteger();
        GqlHardeningReport gql = new GqlHardeningReport(() -> {
            runs.incrementAndGet();
            return EMPTY_REPORT;
        }, DEFAULTS);

        gql.getCheckedAt();
        gql.getChecks();

        assertThat(runs).hasValue(1);
    }
}
