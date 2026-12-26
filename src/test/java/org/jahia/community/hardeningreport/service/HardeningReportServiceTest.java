package org.jahia.community.hardeningreport.service;

import org.jahia.community.hardeningreport.FakeFacts;
import org.jahia.community.hardeningreport.MovingClock;
import org.jahia.community.hardeningreport.model.HardeningReport;
import org.jahia.modules.sam.Probe;
import org.jahia.modules.sam.ProbeStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceRegistration;

import java.time.Duration;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HardeningReportServiceTest {
    private final FakeFacts facts = new FakeFacts();
    private final BundleContext context = mock(BundleContext.class);
    @SuppressWarnings("unchecked")
    private final ServiceRegistration<Probe> registration = mock(ServiceRegistration.class);
    private final MovingClock clock = new MovingClock();
    private final HardeningReportService service = new HardeningReportService(clock);

    @BeforeEach
    void setUp() {
        when(context.registerService(eq(Probe.class), any(Probe.class), isNull())).thenReturn(registration);
        service.setFacts(facts);
    }

    private ArgumentCaptor<Probe> registeredProbes(int expected) {
        ArgumentCaptor<Probe> probes = ArgumentCaptor.forClass(Probe.class);
        verify(context, times(expected)).registerService(eq(Probe.class), probes.capture(), isNull());
        return probes;
    }

    @Test
    void activationRegistersOneProbePerCheck() {
        service.activate(context, Map.of());

        assertThat(registeredProbes(14).getAllValues().stream().map(Probe::getName).collect(Collectors.toList()))
                .contains("HardeningOperatingMode", "HardeningKarafSshConsole").doesNotHaveDuplicates();
    }

    @Test
    void aRegisteredProbeReadsTheReportOfTheService() {
        facts.operatingMode = "development";
        service.activate(context, Map.of());

        Probe probe = registeredProbes(14).getAllValues().stream()
                .filter(p -> p.getName().equals("HardeningOperatingMode")).findFirst().orElseThrow();

        assertThat(probe.getStatus().getHealth()).isEqualTo(ProbeStatus.Health.YELLOW);
    }

    @Test
    void aProbeFollowsTheHighestHealthOfTheNewConfiguration() {
        facts.operatingMode = "development";
        service.activate(context, Map.of());
        service.modified(Map.of("maxHealth", "RED"));

        Probe probe = registeredProbes(28).getAllValues().stream()
                .filter(p -> p.getName().equals("HardeningOperatingMode")).reduce((first, second) -> second).orElseThrow();

        assertThat(probe.getStatus().getHealth()).isEqualTo(ProbeStatus.Health.RED);
    }

    @Test
    void aConfigurationChangeReplacesTheProbesAndLeavesOutADisabledCheck() {
        service.activate(context, Map.of());

        service.modified(Map.of("disabledChecks", "KarafSshConsole"));

        verify(registration, times(14)).unregister();
        registeredProbes(27);
        assertThat(service.getReport(false).find("KarafSshConsole")).isEmpty();
    }

    @Test
    void deactivationUnregistersEveryProbe() {
        service.activate(context, Map.of());

        service.deactivate();

        verify(registration, times(14)).unregister();
    }

    @Test
    void deactivationGoesOnWhenAProbeIsAlreadyUnregistered() {
        doThrow(new IllegalStateException("already unregistered")).when(registration).unregister();
        service.activate(context, Map.of());

        service.deactivate();

        verify(registration, times(14)).unregister();
    }

    @Test
    void refreshGivesANewReportOnceTheLastOneHasTheMinimumAge() {
        service.activate(context, Map.of());
        HardeningReport first = service.getReport(false);
        clock.advance(Duration.ofSeconds(1));

        assertThat(service.getReport(false)).isSameAs(first);
        assertThat(service.getReport(true)).isNotSameAs(first);
    }

    @Test
    void refreshRightAfterAReportReusesIt() {
        service.activate(context, Map.of());
        HardeningReport first = service.getReport(false);

        assertThat(service.getReport(true)).isSameAs(first);
    }

    @Test
    void theServiceOfJahiaReadsTheSystemClock() {
        HardeningReportService stock = new HardeningReportService();
        stock.setFacts(facts);
        stock.activate(context, Map.of());

        assertThat(stock.getReport(false).getCheckedAt()).isAfter(clock.instant());
    }

    @Test
    void givesTheSettingsOfTheLastConfiguration() {
        service.activate(context, Map.of());
        assertThat(service.getSettings().getMaxHealthName()).isEqualTo("YELLOW");

        service.modified(Map.of("maxHealth", "RED", "disabledChecks", "KarafSshConsole"));

        assertThat(service.getSettings().getMaxHealthName()).isEqualTo("RED");
        assertThat(service.getSettings().getDisabledChecks()).containsExactly("KarafSshConsole");
    }
}
