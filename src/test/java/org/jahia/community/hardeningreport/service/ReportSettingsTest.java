package org.jahia.community.hardeningreport.service;

import org.jahia.community.hardeningreport.model.Status;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ReportSettingsTest {

    @Test
    void anEmptyConfigurationGivesTheDefaults() {
        ReportSettings settings = ReportSettings.from(Map.of());

        assertThat(settings.getCacheTtl()).isEqualTo(Duration.ofSeconds(300));
        assertThat(settings.getMaxHealth()).isEqualTo(Status.WARN);
        assertThat(settings.getRiskyModules()).containsExactly("extended-groovy-console", "osgi-configurations-manager");
        assertThat(settings.getDisabledChecks()).isEmpty();
    }

    @Test
    void readsEachValue() {
        Map<String, Object> config = new HashMap<>();
        config.put("cacheTtl", 60L);
        config.put("maxHealth", "red");
        config.put("riskyModules", " a , b ,");
        config.put("disabledChecks", "KarafSshConsole, RiskyModules");

        ReportSettings settings = ReportSettings.from(config);

        assertThat(settings.getCacheTtl()).isEqualTo(Duration.ofSeconds(60));
        assertThat(settings.getMaxHealth()).isEqualTo(Status.FAIL);
        assertThat(settings.getRiskyModules()).containsExactly("a", "b");
        assertThat(settings.getDisabledChecks()).containsExactlyInAnyOrder("KarafSshConsole", "RiskyModules");
    }

    @Test
    void anInvalidValueTakesItsDefault() {
        Map<String, Object> config = new HashMap<>();
        config.put("cacheTtl", "soon");
        config.put("maxHealth", "PURPLE");

        ReportSettings settings = ReportSettings.from(config);

        assertThat(settings.getCacheTtl()).isEqualTo(Duration.ofSeconds(300));
        assertThat(settings.getMaxHealth()).isEqualTo(Status.WARN);
    }

    @Test
    void aNegativeCacheDurationTakesItsDefault() {
        assertThat(ReportSettings.from(Map.of("cacheTtl", "-5")).getCacheTtl()).isEqualTo(Duration.ofSeconds(300));
    }

    @Test
    void greenAsHighestHealthNeverRaisesAProbe() {
        assertThat(ReportSettings.from(Map.of("maxHealth", "GREEN")).getMaxHealth()).isEqualTo(Status.PASS);
    }

    @Test
    void equalSettingsAreEqual() {
        assertThat(ReportSettings.from(Map.of("cacheTtl", "60"))).isEqualTo(ReportSettings.from(Map.of("cacheTtl", 60)))
                .hasSameHashCodeAs(ReportSettings.from(Map.of("cacheTtl", 60)));
    }
}
