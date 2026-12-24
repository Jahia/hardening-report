package org.jahia.community.hardeningreport.model;

/** One line of the report: a check and its result. */
public final class CheckOutcome {
    private final String id;
    private final Severity severity;
    private final String description;
    private final CheckResult result;

    public CheckOutcome(String id, Severity severity, String description, CheckResult result) {
        this.id = id;
        this.severity = severity;
        this.description = description;
        this.result = result;
    }

    public String getId() {
        return id;
    }

    public Severity getSeverity() {
        return severity;
    }

    public String getDescription() {
        return description;
    }

    public CheckResult getResult() {
        return result;
    }
}
