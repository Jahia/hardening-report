package org.jahia.community.hardeningreport.service;

import org.jahia.community.hardeningreport.checks.Checks;
import org.jahia.community.hardeningreport.model.Status;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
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
    void namesTheDisabledChecksThatAreNotCheckIds() {
        ReportSettings settings = ReportSettings.from(Map.of("disabledChecks", "KarafSshConsole, riskymodules, Karaf"));

        assertThat(ReportSettings.unknownCheckIds(settings.getDisabledChecks())).containsExactly("Karaf", "riskymodules");
        assertThat(settings.getDisabledChecks()).contains("KarafSshConsole");
    }

    @Test
    void everyCheckIdIsAKnownDisabledCheck() {
        assertThat(ReportSettings.unknownCheckIds(Checks.ids())).isEmpty();
    }

    @Test
    void equalSettingsAreEqual() {
        assertThat(ReportSettings.from(Map.of("cacheTtl", "60"))).isEqualTo(ReportSettings.from(Map.of("cacheTtl", 60)))
                .hasSameHashCodeAs(ReportSettings.from(Map.of("cacheTtl", 60)));
    }

    @Test
    void anIdForTheLogHoldsNoControlCharacterSoThatItCannotForgeALogLine() {
        String forged = "Karaf\r\n2026-01-01 ERROR forged\tline\u0000\u001b[31m\u0085\u2028\u202Eend";

        String logged = ReportSettings.forLog(List.of(forged));

        assertThat(logged).isEqualTo("Karaf??2026-01-01 ERROR forged?line??[31m???end");
    }

    @Test
    void aPrintableIdForTheLogIsUnchanged() {
        assertThat(ReportSettings.forLog(List.of("Karaf", "riskymodules", "\u00e9t\u00e9"))).isEqualTo("Karaf, riskymodules, \u00e9t\u00e9");
    }

    @Test
    void aLongIdForTheLogIsCutAtItsMaximumLength() {
        String longId = "a".repeat(ReportSettings.MAX_LOGGED_ID_LENGTH + 50);

        String logged = ReportSettings.forLog(List.of(longId, "Karaf"));

        assertThat(logged).isEqualTo("a".repeat(ReportSettings.MAX_LOGGED_ID_LENGTH) + "..., Karaf");
    }

    @Test
    void anIdOfTheMaximumLengthIsNotCut() {
        String id = "a".repeat(ReportSettings.MAX_LOGGED_ID_LENGTH);

        assertThat(ReportSettings.forLog(List.of(id))).isEqualTo(id);
    }

    @Test
    void aLongListOfIdsForTheLogIsCutAtItsMaximumLength() {
        List<String> ids = Collections.nCopies(ReportSettings.MAX_LOGGED_IDS_LENGTH, "unknown");

        String logged = ReportSettings.forLog(ids);

        assertThat(logged).hasSize(ReportSettings.MAX_LOGGED_IDS_LENGTH + "...".length()).startsWith("unknown, unknown").endsWith("...");
    }

    @Test
    void aCharacterOutsideTheBasicPlaneIsNotCutInTwo() {
        String id = "a".repeat(ReportSettings.MAX_LOGGED_ID_LENGTH - 1) + "\uD83D\uDE00" + "tail";

        String logged = ReportSettings.forLog(List.of(id));

        assertThat(logged).isEqualTo("a".repeat(ReportSettings.MAX_LOGGED_ID_LENGTH - 1) + "\uD83D\uDE00...");
    }

    @Test
    void givesTheNameOfTheHighestHealthThatTheSettingTakes() {
        assertThat(ReportSettings.from(Map.of()).getMaxHealthName()).isEqualTo("YELLOW");
        assertThat(ReportSettings.from(Map.of("maxHealth", " red ")).getMaxHealthName()).isEqualTo("RED");
        assertThat(ReportSettings.from(Map.of("maxHealth", "green")).getMaxHealthName()).isEqualTo("GREEN");
    }

    @Test
    void anInvalidHighestHealthHasTheNameOfTheDefault() {
        assertThat(ReportSettings.from(Map.of("maxHealth", "purple")).getMaxHealthName()).isEqualTo("YELLOW");
    }
}
