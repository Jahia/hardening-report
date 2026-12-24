package org.jahia.community.hardeningreport.model;

/** The outcome of one check, from the best to the worst. UNKNOWN means that the check could not read its input. */
public enum Status {
    PASS, UNKNOWN, WARN, FAIL
}
