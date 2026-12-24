package org.jahia.community.hardeningreport.service;

import org.jahia.community.hardeningreport.model.Status;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** The immutable settings of the report, read from the OSGi configuration. An invalid value takes its default. */
public final class ReportSettings {
    static final String CACHE_TTL = "cacheTtl";
    static final String MAX_HEALTH = "maxHealth";
    static final String RISKY_MODULES = "riskyModules";
    static final String DISABLED_CHECKS = "disabledChecks";
    static final long DEFAULT_CACHE_TTL_SECONDS = 300;
    static final String DEFAULT_MAX_HEALTH = "YELLOW";
    static final String DEFAULT_RISKY_MODULES = "extended-groovy-console,osgi-configurations-manager";

    private static final Logger logger = LoggerFactory.getLogger(ReportSettings.class);
    /** The probe health names of the setting, and the worst check status that each one lets a probe show. */
    private static final Map<String, Status> HEALTH_CAPS = Map.of("GREEN", Status.PASS, "YELLOW", Status.WARN, "RED", Status.FAIL);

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

    public static ReportSettings from(Map<String, ?> config) {
        return new ReportSettings(Duration.ofSeconds(cacheTtl(config.get(CACHE_TTL))), maxHealth(config.get(MAX_HEALTH)),
                List.copyOf(list(config.get(RISKY_MODULES), DEFAULT_RISKY_MODULES)),
                Set.copyOf(list(config.get(DISABLED_CHECKS), "")));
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

    /** @return how long a report is reused */
    public Duration getCacheTtl() {
        return cacheTtl;
    }

    /** @return the worst check status that a probe shows: PASS for GREEN, WARN for YELLOW, FAIL for RED */
    public Status getMaxHealth() {
        return maxHealth;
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
