package org.jahia.community.hardeningreport.service;

import org.jahia.community.hardeningreport.FakeFacts;
import org.jahia.community.hardeningreport.MovingClock;
import org.jahia.community.hardeningreport.model.CheckOutcome;
import org.jahia.community.hardeningreport.model.HardeningReport;
import org.jahia.community.hardeningreport.model.Status;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationTargetException;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
    void refreshComputesANewReportOnceTheLastOneHasTheMinimumAge() {
        HardeningReport first = engine.report(settings, false);
        clock.advance(ReportEngine.MIN_REPORT_AGE);

        assertThat(engine.report(settings, true)).isNotSameAs(first);
    }

    @Test
    void refreshReusesAReportYoungerThanTheMinimumAge() {
        HardeningReport first = engine.report(settings, false);
        clock.advance(ReportEngine.MIN_REPORT_AGE.minusMillis(1));

        assertThat(engine.report(settings, true)).isSameAs(first);
    }

    @Test
    void aCacheDurationOfZeroStillReusesAReportYoungerThanTheMinimumAge() {
        ReportSettings noCache = ReportSettings.from(Map.of("cacheTtl", "0"));
        HardeningReport first = engine.report(noCache, false);
        clock.advance(ReportEngine.MIN_REPORT_AGE.minusMillis(1));

        HardeningReport second = engine.report(noCache, false);
        clock.advance(Duration.ofMillis(1));
        HardeningReport third = engine.report(noCache, false);

        assertThat(second).isSameAs(first);
        assertThat(third).isNotSameAs(first);
    }

    @Test
    void newSettingsComputeANewReportAtOnce() {
        HardeningReport first = engine.report(settings, false);

        HardeningReport second = engine.report(ReportSettings.from(Map.of("disabledChecks", "KarafSshConsole")), false);

        assertThat(second).isNotSameAs(first);
        assertThat(second.find("KarafSshConsole")).isEmpty();
        assertThat(second.getOutcomes()).hasSize(13);
    }

    @Test
    void aReportDatedAfterTheClockIsNotReused() {
        HardeningReport first = engine.report(settings, false);
        clock.advance(Duration.ofHours(-1));

        assertThat(engine.report(settings, false)).isNotSameAs(first);
    }

    @Test
    void aCheckThatThrowsIsAnErrorAndTheOtherChecksStillRun() {
        facts.failing = true;

        HardeningReport report = engine.report(settings, false);

        CheckOutcome csrf = report.find("CsrfGuard").orElseThrow();
        assertThat(csrf.getResult().getStatus()).isEqualTo(Status.ERROR);
        assertThat(csrf.getResult().getMessage()).contains("FactsException").doesNotContain("unreadable");
        assertThat(csrf.getResult().getRemediation()).contains("Jahia log");
        assertThat(report.find("OperatingMode")).map(o -> o.getResult().getStatus()).contains(Status.PASS);
    }

    @Test
    void theMessageOfACheckThatThrowsNamesTheClassOfTheRootCauseAndNotItsWrappers() {
        facts.failing = true;
        facts.failureCause = new InvocationTargetException(new IllegalStateException("/var/jahia/secret"));

        HardeningReport report = engine.report(settings, false);

        CheckOutcome csrf = report.find("CsrfGuard").orElseThrow();
        assertThat(csrf.getResult().getStatus()).isEqualTo(Status.ERROR);
        assertThat(csrf.getResult().getMessage()).contains("(IllegalStateException)")
                .doesNotContain("FactsException", "InvocationTargetException", "secret");
    }

    @Test
    void theMessageOfACheckThatThrowsStopsAtTheLastNewCauseOfACycle() {
        IllegalStateException first = new IllegalStateException("first");
        IllegalArgumentException second = new IllegalArgumentException("second", first);
        first.initCause(second);
        facts.failing = true;
        facts.failureCause = first;

        HardeningReport report = engine.report(settings, false);

        CheckOutcome csrf = report.find("CsrfGuard").orElseThrow();
        assertThat(csrf.getResult().getStatus()).isEqualTo(Status.ERROR);
        assertThat(csrf.getResult().getMessage()).contains("(IllegalArgumentException)");
    }

    @Test
    void theRootCauseOfALongChainIsSearchedOnlyToABoundedDepth() {
        Throwable chain = new IllegalStateException("deepest");
        for (int depth = 0; depth < ReportEngine.MAX_CAUSE_DEPTH + 5; depth++) {
            chain = new IllegalArgumentException("level " + depth, chain);
        }

        Throwable found = ReportEngine.rootCause(chain);

        assertThat(found).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theMessageNamesTheFullClassOfARootCauseThatHasNoSimpleName() {
        RuntimeException anonymous = new RuntimeException("anonymous") {
            private static final long serialVersionUID = 1L;
        };

        assertThat(ReportEngine.classNameOf(anonymous)).isEqualTo(anonymous.getClass().getName()).isNotEmpty();
    }

    @Test
    void aFatalErrorOfTheJvmIsNotTurnedIntoAnErrorResult() {
        facts.introspectionFailure = new OutOfMemoryError("simulated");

        assertThatThrownBy(() -> engine.report(settings, false)).isInstanceOf(OutOfMemoryError.class);
    }

    @Test
    void aCheckThatMeetsALinkageErrorIsAnErrorAndTheOtherChecksStillRun() {
        facts.introspectionFailure = new NoSuchMethodError("DXGraphQLConfig.isIntrospectionCheckEnabled()Z");

        HardeningReport report = engine.report(settings, false);

        CheckOutcome introspection = report.find("GraphqlIntrospection").orElseThrow();
        assertThat(introspection.getResult().getStatus()).isEqualTo(Status.ERROR);
        assertThat(introspection.getResult().getMessage()).contains("NoSuchMethodError").doesNotContain("DXGraphQLConfig");
        assertThat(introspection.getResult().getRemediation()).contains("Jahia log");
        assertThat(report.getOutcomes()).hasSize(14);
        assertThat(report.find("OperatingMode")).map(o -> o.getResult().getStatus()).contains(Status.PASS);
    }

    @Test
    void aCheckThatThisJahiaCannotAnswerStaysUnknown() {
        facts.introspectionCheck = Optional.empty();

        HardeningReport report = engine.report(settings, false);

        assertThat(report.find("GraphqlIntrospection")).map(o -> o.getResult().getStatus()).contains(Status.UNKNOWN);
    }
}
