package org.jahia.community.hardeningreport.facts;

/** A source of facts could not be read. */
public class FactsException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public FactsException(String message, Throwable cause) {
        super(message, cause);
    }
}
