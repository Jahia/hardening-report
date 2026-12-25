package org.jahia.community.hardeningreport.probes;

import org.jahia.community.hardeningreport.checks.OperatingModeCheck;
import org.jahia.community.hardeningreport.model.CheckOutcome;
import org.jahia.community.hardeningreport.model.CheckResult;
import org.jahia.community.hardeningreport.model.HardeningReport;
import org.jahia.community.hardeningreport.model.Severity;
import org.jahia.community.hardeningreport.model.Status;
import org.jahia.modules.sam.ProbeSeverity;
import org.jahia.modules.sam.ProbeStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class HardeningProbeTest {
    private static final OperatingModeCheck CHECK = new OperatingModeCheck();

    private static HardeningProbe probe(CheckResult result, Status maxHealth) {
        HardeningReport report = new HardeningReport(Instant.parse("2026-12-23T10:00:00Z"),
                List.of(new CheckOutcome(CHECK.id(), Severity.HIGH, CHECK.description(), result)));
        return new HardeningProbe(CHECK, () -> report, () -> maxHealth);
    }

    @Test
    void nameSeverityAndDescriptionComeFromTheCheck() {
        HardeningProbe probe = probe(CheckResult.pass("ok"), Status.WARN);

        assertThat(probe.getName()).isEqualTo("HardeningOperatingMode");
        assertThat(probe.getDefaultSeverity()).isEqualTo(ProbeSeverity.HIGH);
        assertThat(probe.getDescription()).isEqualTo(CHECK.description());
    }

    @Test
    void aPassedCheckIsGreen() {
        ProbeStatus status = probe(CheckResult.pass("All good."), Status.WARN).getStatus();

        assertThat(status.getHealth()).isEqualTo(ProbeStatus.Health.GREEN);
        assertThat(status.getMessage()).isEqualTo("All good.");
    }

    @Test
    void aWarningIsYellowAndGivesTheFix() {
        ProbeStatus status = probe(CheckResult.warn("Weak.", "Do this."), Status.WARN).getStatus();

        assertThat(status.getHealth()).isEqualTo(ProbeStatus.Health.YELLOW);
        assertThat(status.getMessage()).isEqualTo("Weak. Fix: Do this.");
    }

    @Test
    void aFailureIsYellowByDefaultSoThatTheHealthCheckKeepsItsStatus() {
        assertThat(probe(CheckResult.fail("Bad.", "Do this."), Status.WARN).getStatus().getHealth())
                .isEqualTo(ProbeStatus.Health.YELLOW);
    }

    @Test
    void aFailureIsRedWhenTheSettingAllowsRed() {
        assertThat(probe(CheckResult.fail("Bad.", "Do this."), Status.FAIL).getStatus().getHealth())
                .isEqualTo(ProbeStatus.Health.RED);
    }

    @Test
    void nothingIsRaisedWhenTheHighestHealthIsGreen() {
        ProbeStatus status = probe(CheckResult.fail("Bad.", "Do this."), Status.PASS).getStatus();

        assertThat(status.getHealth()).isEqualTo(ProbeStatus.Health.GREEN);
        assertThat(status.getMessage()).contains("Bad.");
    }

    @Test
    void anUnknownResultIsGreenAndSaysThatTheCheckDidNotRun() {
        ProbeStatus status = probe(CheckResult.unknown("No input."), Status.FAIL).getStatus();

        assertThat(status.getHealth()).isEqualTo(ProbeStatus.Health.GREEN);
        assertThat(status.getMessage()).isEqualTo("Not checked: No input.");
    }

    @Test
    void aCheckThatFailedToRunIsYellowAndGivesTheFix() {
        ProbeStatus status = probe(CheckResult.error("Did not run.", "Read the log."), Status.WARN).getStatus();

        assertThat(status.getHealth()).isEqualTo(ProbeStatus.Health.YELLOW);
        assertThat(status.getMessage()).isEqualTo("Did not run. Fix: Read the log.");
    }

    @Test
    void aCheckThatFailedToRunIsNeverRed() {
        assertThat(probe(CheckResult.error("Did not run.", "Read the log."), Status.FAIL).getStatus().getHealth())
                .isEqualTo(ProbeStatus.Health.YELLOW);
    }

    @Test
    void aCheckThatFailedToRunIsGreenWhenTheHighestHealthIsGreen() {
        assertThat(probe(CheckResult.error("Did not run.", "Read the log."), Status.PASS).getStatus().getHealth())
                .isEqualTo(ProbeStatus.Health.GREEN);
    }

    @Test
    void aReportThatCannotBeBuiltGivesAYellowProbeThatSaysNotChecked() {
        HardeningProbe probe = new HardeningProbe(CHECK, () -> {
            throw new NoSuchMethodError("Checks.all()");
        }, () -> Status.FAIL);

        ProbeStatus status = probe.getStatus();

        assertThat(status.getHealth()).isEqualTo(ProbeStatus.Health.YELLOW);
        assertThat(status.getMessage()).startsWith("Not checked").contains("NoSuchMethodError", " Fix: ")
                .doesNotContain("Checks.all");
    }

    @Test
    void aReportThatCannotBeBuiltKeepsTheProbeGreenWhenTheHighestHealthIsGreen() {
        HardeningProbe probe = new HardeningProbe(CHECK, () -> {
            throw new IllegalStateException("no engine");
        }, () -> Status.PASS);

        ProbeStatus status = probe.getStatus();

        assertThat(status.getHealth()).isEqualTo(ProbeStatus.Health.GREEN);
        assertThat(status.getMessage()).startsWith("Not checked").contains("IllegalStateException");
    }

    @Test
    void anErrorOfTheJvmWhileTheReportIsBuiltGivesAYellowProbeAndDoesNotLeaveTheProbe() {
        HardeningProbe probe = new HardeningProbe(CHECK, () -> {
            throw new StackOverflowError();
        }, () -> Status.WARN);

        ProbeStatus status = probe.getStatus();

        assertThat(status.getHealth()).isEqualTo(ProbeStatus.Health.YELLOW);
        assertThat(status.getMessage()).startsWith("Not checked: the report could not be built (StackOverflowError)")
                .contains(" Fix: ");
    }

    @Test
    void anErrorOfTheJvmWhileTheReportIsBuiltKeepsTheProbeGreenWhenTheHighestHealthIsGreen() {
        HardeningProbe probe = new HardeningProbe(CHECK, () -> {
            throw new StackOverflowError();
        }, () -> Status.PASS);

        ProbeStatus status = probe.getStatus();

        assertThat(status.getHealth()).isEqualTo(ProbeStatus.Health.GREEN);
        assertThat(status.getMessage()).startsWith("Not checked").contains("StackOverflowError");
    }

    @Test
    void anErrorThatIsNotALinkageErrorGivesItsClassNameAndNeverItsMessage() {
        HardeningProbe probe = new HardeningProbe(CHECK, () -> {
            throw new AssertionError("secret text");
        }, () -> Status.WARN);

        ProbeStatus status = probe.getStatus();

        assertThat(status.getHealth()).isEqualTo(ProbeStatus.Health.YELLOW);
        assertThat(status.getMessage()).startsWith("Not checked").contains("AssertionError")
                .doesNotContain("secret text");
    }

    @Test
    void anErrorThatIsNotALinkageErrorKeepsTheProbeGreenWhenTheHighestHealthIsGreen() {
        HardeningProbe probe = new HardeningProbe(CHECK, () -> {
            throw new AssertionError("secret text");
        }, () -> Status.PASS);

        ProbeStatus status = probe.getStatus();

        assertThat(status.getHealth()).isEqualTo(ProbeStatus.Health.GREEN);
        assertThat(status.getMessage()).contains("AssertionError").doesNotContain("secret text");
    }

    @Test
    void aProbeAnswersEvenWhenTheSettingsFailWithAnErrorOfTheJvm() {
        HardeningProbe probe = new HardeningProbe(CHECK, () -> {
            throw new StackOverflowError();
        }, () -> {
            throw new AssertionError("secret text");
        });

        ProbeStatus status = probe.getStatus();

        assertThat(status.getHealth()).isEqualTo(ProbeStatus.Health.YELLOW);
        assertThat(status.getMessage()).startsWith("Not checked").doesNotContain("secret text");
    }

    @Test
    void aProbeAnswersEvenWhenTheSettingsCannotBeRead() {
        HardeningProbe probe = new HardeningProbe(CHECK, () -> {
            throw new IllegalStateException("no engine");
        }, () -> {
            throw new IllegalStateException("no settings");
        });

        ProbeStatus status = probe.getStatus();

        assertThat(status.getHealth()).isEqualTo(ProbeStatus.Health.YELLOW);
        assertThat(status.getMessage()).startsWith("Not checked");
    }

    @Test
    void aCheckAbsentFromTheReportIsGreen() {
        HardeningReport empty = new HardeningReport(Instant.now(), List.of());

        ProbeStatus status = new HardeningProbe(CHECK, () -> empty, () -> Status.FAIL).getStatus();

        assertThat(status.getHealth()).isEqualTo(ProbeStatus.Health.GREEN);
        assertThat(status.getMessage()).startsWith("Not checked");
    }
}
