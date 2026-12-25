package org.jahia.community.hardeningreport.model;

import java.util.Objects;

/** The immutable result of one check: its status, what the check saw, and what to do when there is something to do. */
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

    /** For a check that failed to run. The remediation says where to find the cause. */
    public static CheckResult error(String message, String remediation) {
        return new CheckResult(Status.ERROR, message, remediation);
    }

    /** For a check that this Jahia cannot answer. */
    public static CheckResult unknown(String message) {
        return new CheckResult(Status.UNKNOWN, message, "");
    }

    public Status getStatus() {
        return status;
    }

    public String getMessage() {
        return message;
    }

    /** @return what to do, empty when the check passed or when this Jahia cannot tell */
    public String getRemediation() {
        return remediation;
    }
}
