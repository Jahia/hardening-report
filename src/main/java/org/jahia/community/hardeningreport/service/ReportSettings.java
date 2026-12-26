package org.jahia.community.hardeningreport.service;

import org.jahia.community.hardeningreport.checks.Checks;
import org.jahia.community.hardeningreport.model.Status;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The immutable settings of the report, read from the OSGi configuration. An invalid value takes its default, and
 * an unknown check id is ignored. The log reports both.
 */
public final class ReportSettings {
    static final String CACHE_TTL = "cacheTtl";
    static final String MAX_HEALTH = "maxHealth";
    static final String RISKY_MODULES = "riskyModules";
    static final String DISABLED_CHECKS = "disabledChecks";
    static final long DEFAULT_CACHE_TTL_SECONDS = 300;
    /** The log shows this many characters of one unknown check id at most. */
    static final int MAX_LOGGED_ID_LENGTH = 64;
    /** The log shows this many characters of the list of the unknown check ids at most. */
    static final int MAX_LOGGED_IDS_LENGTH = 512;
    private static final char NOT_PRINTABLE = '?';
    private static final String CUT = "...";
    private static final String YELLOW = "YELLOW";
    static final String DEFAULT_MAX_HEALTH = YELLOW;
    static final String DEFAULT_RISKY_MODULES = "extended-groovy-console,osgi-configurations-manager";

    private static final Logger logger = LoggerFactory.getLogger(ReportSettings.class);
    /** The probe health names of the setting, and the worst check status that each one lets a probe show. */
    private static final Map<String, Status> HEALTH_CAPS = Map.of("GREEN", Status.PASS, YELLOW, Status.WARN, "RED", Status.FAIL);

    private final Duration cacheTtl;
    private final Status maxHealth;
    private final List<String> riskyModules;
    private final Set<String> disabledChecks;

    private ReportSettings(Duration cacheTtl, Status maxHealth, List<String> riskyModules, Set<String> disabledChecks) {
        this.cacheTtl = cacheTtl;
        this.maxHealth = maxHealth;
        this.riskyModules = riskyModules;
        this.disabledChecks = disabledChecks;
    }

    /** Reads the settings, and reports each invalid value in the log. Call it once for each configuration change. */
    public static ReportSettings from(Map<String, ?> config) {
        Set<String> disabledChecks = Set.copyOf(list(config.get(DISABLED_CHECKS), ""));
        warnAboutUnknownCheckIds(disabledChecks);
        return new ReportSettings(Duration.ofSeconds(cacheTtl(config.get(CACHE_TTL))), maxHealth(config.get(MAX_HEALTH)),
                List.copyOf(list(config.get(RISKY_MODULES), DEFAULT_RISKY_MODULES)), disabledChecks);
    }

    /** @return the ids that name no check, sorted. An id has the exact case of the check. */
    public static List<String> unknownCheckIds(Collection<String> ids) {
        List<String> known = Checks.ids();
        return ids.stream().filter(id -> !known.contains(id)).sorted().collect(Collectors.toList());
    }

    /** A wrong id disables nothing, so the log names it: the person who wrote it believes that the check is off. */
    private static void warnAboutUnknownCheckIds(Collection<String> ids) {
        List<String> unknown = unknownCheckIds(ids);
        if (!unknown.isEmpty() && logger.isWarnEnabled()) {
            logger.warn("Unknown check ids in {}, which disable nothing: {}. The check ids are: {}", DISABLED_CHECKS,
                    forLog(unknown), Checks.ids());
        }
    }

    /**
     * The ids come from the configuration as a person wrote them. A line break in one of them would start a new
     * line in the log, which a reader takes for another event, so no control character reaches the log.
     *
     * @return the ids in one line, each one cut at {@link #MAX_LOGGED_ID_LENGTH} characters and the whole line at
     *         {@link #MAX_LOGGED_IDS_LENGTH}
     */
    static String forLog(Collection<String> ids) {
        String line = ids.stream().map(id -> printable(id, MAX_LOGGED_ID_LENGTH)).collect(Collectors.joining(", "));
        return printable(line, MAX_LOGGED_IDS_LENGTH);
    }

    /** @return the first characters of the text, with a mark in place of each character that is not printable */
    private static String printable(String text, int maxLength) {
        StringBuilder printable = new StringBuilder();
        int[] codePoints = text.codePoints().limit(maxLength + 1L).toArray();
        for (int index = 0; index < Math.min(codePoints.length, maxLength); index++) {
            printable.appendCodePoint(isPrintable(codePoints[index]) ? codePoints[index] : NOT_PRINTABLE);
        }
        return codePoints.length > maxLength ? printable.append(CUT).toString() : printable.toString();
    }

    /** Not printable: the control characters, the line separators of Unicode and the format characters. */
    private static boolean isPrintable(int codePoint) {
        switch (Character.getType(codePoint)) {
            case Character.CONTROL:
            case Character.FORMAT:
            case Character.LINE_SEPARATOR:
            case Character.PARAGRAPH_SEPARATOR:
            case Character.SURROGATE:
            case Character.UNASSIGNED:
                return false;
            default:
                return true;
        }
    }

    private static long cacheTtl(Object value) {
        if (value == null) {
            return DEFAULT_CACHE_TTL_SECONDS;
        }
        try {
            long seconds = Long.parseLong(value.toString().trim());
            if (seconds >= 0) {
                return seconds;
            }
        } catch (NumberFormatException e) {
            // reported below, with the negative values
        }
        logger.warn("Invalid {}: the default of {} seconds applies", CACHE_TTL, DEFAULT_CACHE_TTL_SECONDS);
        return DEFAULT_CACHE_TTL_SECONDS;
    }

    private static Status maxHealth(Object value) {
        String name = value == null ? DEFAULT_MAX_HEALTH : value.toString().trim().toUpperCase(Locale.ROOT);
        Status cap = HEALTH_CAPS.get(name);
        if (cap == null) {
            logger.warn("Invalid {}: the default {} applies", MAX_HEALTH, DEFAULT_MAX_HEALTH);
            return HEALTH_CAPS.get(DEFAULT_MAX_HEALTH);
        }
        return cap;
    }

    private static List<String> list(Object value, String defaultValue) {
        String text = value == null ? defaultValue : value.toString();
        return Arrays.stream(text.split(",")).map(String::trim).filter(s -> !s.isEmpty()).collect(Collectors.toList());
    }

    /** @return how long a report is reused. The engine reuses a report for one second at least. */
    public Duration getCacheTtl() {
        return cacheTtl;
    }

    /** @return the worst check status that a probe shows: PASS for GREEN, WARN for YELLOW, FAIL for RED */
    public Status getMaxHealth() {
        return maxHealth;
    }

    /** @return the value of the setting that gives {@link #getMaxHealth()}: GREEN, YELLOW or RED */
    public String getMaxHealthName() {
        return HEALTH_CAPS.entrySet().stream().filter(cap -> cap.getValue() == maxHealth).map(Map.Entry::getKey)
                .findFirst().orElse(DEFAULT_MAX_HEALTH);
    }

    public List<String> getRiskyModules() {
        return riskyModules;
    }

    public Set<String> getDisabledChecks() {
        return disabledChecks;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ReportSettings)) {
            return false;
        }
        ReportSettings other = (ReportSettings) o;
        return cacheTtl.equals(other.cacheTtl) && maxHealth == other.maxHealth && riskyModules.equals(other.riskyModules)
                && disabledChecks.equals(other.disabledChecks);
    }

    @Override
    public int hashCode() {
        return Objects.hash(cacheTtl, maxHealth, riskyModules, disabledChecks);
    }
}
