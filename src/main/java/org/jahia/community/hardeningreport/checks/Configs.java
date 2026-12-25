package org.jahia.community.hardeningreport.checks;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** Reads values of OSGi configurations. */
final class Configs {
    private static final String TRUE = "true";

    private Configs() {
    }

    /** @return true only when the key is present with the value false, whatever its case */
    static boolean isFalse(Optional<Map<String, String>> config, String key) {
        return "false".equalsIgnoreCase(value(config, key));
    }

    static boolean isTrue(Optional<Map<String, String>> config, String key) {
        return TRUE.equalsIgnoreCase(value(config, key));
    }

    /**
     * For a switch that is on only when its value is {@code true}, and on when the key is absent. Any other value
     * switches it off: {@code off}, {@code 0}, an empty value, or {@code true} with a space. The value is not
     * trimmed, because the module that owns such a switch does not trim it.
     *
     * @return true when the key is present with a value other than true, whatever its case
     */
    static boolean isPresentAndNotTrue(Optional<Map<String, String>> config, String key) {
        return config.map(c -> c.get(key)).filter(raw -> !TRUE.equalsIgnoreCase(raw)).isPresent();
    }

    /**
     * As {@link #isPresentAndNotTrue}, for a switch whose owner takes its default, on, for a blank value.
     *
     * @return true when the key is present with a value that is not blank and not true, whatever its case
     */
    static boolean isSetAndNotTrue(Optional<Map<String, String>> config, String key) {
        return config.map(c -> c.get(key)).filter(raw -> !raw.isBlank() && !TRUE.equalsIgnoreCase(raw)).isPresent();
    }

    /** @return the trimmed value, or an empty string when the configuration or the key is absent */
    static String value(Optional<Map<String, String>> config, String key) {
        return config.map(c -> c.get(key)).map(String::trim).orElse("");
    }

    /** @return the entries of a comma-separated value, trimmed, without the empty ones */
    static List<String> list(String value) {
        return Arrays.stream(value.split(",")).map(String::trim).filter(s -> !s.isEmpty()).collect(Collectors.toList());
    }
}
