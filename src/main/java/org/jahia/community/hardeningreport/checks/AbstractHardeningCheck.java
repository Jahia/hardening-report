package org.jahia.community.hardeningreport.checks;

import org.jahia.community.hardeningreport.model.Severity;

/** Holds the id, the severity and the description of a check, so that a check class writes only its evaluation. */
abstract class AbstractHardeningCheck implements HardeningCheck {
    private final String id;
    private final Severity severity;
    private final String description;

    AbstractHardeningCheck(String id, Severity severity, String description) {
        this.id = id;
        this.severity = severity;
        this.description = description;
    }

    @Override
    public final String id() {
        return id;
    }

    @Override
    public final Severity severity() {
        return severity;
    }

    @Override
    public final String description() {
        return description;
    }
}
