package org.jahia.community.hardeningreport.service;

import org.jahia.community.hardeningreport.FakeFacts;
import org.jahia.community.hardeningreport.model.CheckOutcome;
import org.jahia.community.hardeningreport.model.HardeningReport;
import org.jahia.community.hardeningreport.model.Status;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ReportEngineTest {
    private final FakeFacts facts = new FakeFacts();
    private final MovingClock clock = new MovingClock();
    private final ReportEngine engine = new ReportEngine(facts, clock);
    private final ReportSettings settings = ReportSettings.from(Map.of());

    @Test
    void reportHoldsOneOutcomePerCheck() {
        HardeningReport report = engine.report(settings, false);

        assertThat(report.getOutcomes()).hasSize(14);
        assertThat(report.find("OperatingMode")).map(o -> o.getResult().getStatus()).contains(Status.PASS);
    }

    @Test
    void reusesTheReportWithinTheCacheDuration() {
        HardeningReport first = engine.report(settings, false);
        clock.advance(Duration.ofSeconds(299));

        assertThat(engine.report(settings, false)).isSameAs(first);
    }

    @Test
    void computesANewReportAfterTheCacheDuration() {
        HardeningReport first = engine.report(settings, false);
        clock.advance(Duration.ofSeconds(300));
        facts.operatingMode = "development";

        HardeningReport second = engine.report(settings, false);

        assertThat(second).isNotSameAs(first);
        assertThat(second.find("OperatingMode")).map(o -> o.getResult().getStatus()).contains(Status.FAIL);
    }

    @Test
    void refreshComputesANewReportAtOnce() {
        HardeningReport first = engine.report(settings, false);

        assertThat(engine.report(settings, true)).isNotSameAs(first);
    }

    @Test
    void newSettingsComputeANewReport() {
        HardeningReport first = engine.report(settings, false);

        HardeningReport second = engine.report(ReportSettings.from(Map.of("disabledChecks", "KarafSshConsole")), false);

        assertThat(second).isNotSameAs(first);
        assertThat(second.find("KarafSshConsole")).isEmpty();
        assertThat(second.getOutcomes()).hasSize(13);
    }

    @Test
    void aCheckThatCannotReadItsInputIsUnknownAndTheOtherChecksStillRun() {
        facts.failing = true;

        HardeningReport report = engine.report(settings, false);

        CheckOutcome csrf = report.find("CsrfGuard").orElseThrow();
        assertThat(csrf.getResult().getStatus()).isEqualTo(Status.UNKNOWN);
        assertThat(csrf.getResult().getMessage()).contains("FactsException").doesNotContain("unreadable");
        assertThat(report.find("OperatingMode")).map(o -> o.getResult().getStatus()).contains(Status.PASS);
    }

    /** A clock that a test moves forward. */
    private static final class MovingClock extends Clock {
        private Instant now = Instant.parse("2026-12-23T10:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
