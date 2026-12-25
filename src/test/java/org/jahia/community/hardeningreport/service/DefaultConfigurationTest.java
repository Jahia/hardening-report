package org.jahia.community.hardeningreport.service;

import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class DefaultConfigurationTest {
    private static final String SHIPPED_FILE = "/META-INF/configurations/org.jahia.community.hardeningreport.cfg";
    /** Without this exact first line, a deployment overwrites the changes of the administrator. */
    private static final String KEEP_MARKER = "# default configuration - won't be overridden";

    @Test
    void theShippedConfigurationStartsWithTheLineThatKeepsTheChangesOfTheAdministrator() throws IOException {
        String firstLine;

        try (InputStream file = DefaultConfigurationTest.class.getResourceAsStream(SHIPPED_FILE)) {
            assertThat(file).as("the default configuration on the classpath").isNotNull();
            firstLine = new BufferedReader(new InputStreamReader(file, StandardCharsets.UTF_8)).readLine();
        }

        assertThat(firstLine).isEqualTo(KEEP_MARKER);
    }
}
