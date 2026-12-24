package org.jahia.community.hardeningreport.model;

import java.util.Objects;

/** The immutable result of one check: its status, what the check saw, and the fix when there is one. */
public final class CheckResult {
    private final Status status;
    private final String message;
    private final String remediation;

    private CheckResult(Status status, String message, String remediation) {
        this.status = Objects.requireNonNull(status);
        this.message = Objects.requireNonNull(message);
        this.remediation = Objects.requireNonNull(remediation);
    }

    public static CheckResult pass(String message) {
        return new CheckResult(Status.PASS, message, "");
    }

    public static CheckResult warn(String message, String remediation) {
        return new CheckResult(Status.WARN, message, remediation);
    }

    public static CheckResult fail(String message, String remediation) {
        return new CheckResult(Status.FAIL, message, remediation);
    }

    public static CheckResult unknown(String message) {
        return new CheckResult(Status.UNKNOWN, message, "");
    }

    public Status getStatus() {
        return status;
    }

    public String getMessage() {
        return message;
    }

    /** @return the fix, empty when the check passed or could not run */
    public String getRemediation() {
        return remediation;
    }
}
