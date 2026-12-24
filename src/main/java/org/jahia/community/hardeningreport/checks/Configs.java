package org.jahia.community.hardeningreport.checks;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** Reads values of OSGi configurations. */
final class Configs {

    private Configs() {
    }

    /** @return true only when the key is present with the value false, whatever its case */
    static boolean isFalse(Optional<Map<String, String>> config, String key) {
        return "false".equalsIgnoreCase(value(config, key));
    }

    static boolean isTrue(Optional<Map<String, String>> config, String key) {
        return "true".equalsIgnoreCase(value(config, key));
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
