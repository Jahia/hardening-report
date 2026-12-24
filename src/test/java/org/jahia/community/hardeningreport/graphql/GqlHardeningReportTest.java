package org.jahia.community.hardeningreport.graphql;

import org.jahia.community.hardeningreport.model.CheckOutcome;
import org.jahia.community.hardeningreport.model.CheckResult;
import org.jahia.community.hardeningreport.model.HardeningReport;
import org.jahia.community.hardeningreport.model.Severity;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class GqlHardeningReportTest {

    @Test
    void reportGivesItsTimeAndOneEntryPerCheckWithTheTrueStatus() {
        HardeningReport report = new HardeningReport(Instant.parse("2026-12-23T10:00:00Z"), List.of(
                new CheckOutcome("OperatingMode", Severity.HIGH, "Checks the mode", CheckResult.fail("Bad.", "Do this.")),
                new CheckOutcome("CsrfGuard", Severity.HIGH, "Checks CSRF", CheckResult.pass("Good."))));

        GqlHardeningReport gql = new GqlHardeningReport(report);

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

        GqlHardeningCheck check = new GqlHardeningReport(report).getChecks().get(0);

        assertThat(check.getStatus()).isEqualTo("ERROR");
        assertThat(check.getMessage()).isEqualTo("Did not run.");
        assertThat(check.getRemediation()).isEqualTo("Read the log.");
    }
}
