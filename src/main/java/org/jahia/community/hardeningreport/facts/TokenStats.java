package org.jahia.community.hardeningreport.facts;

/**
 * The count of the active personal API tokens that have no expiry date. The count stops at a limit: truncated
 * then says that more tokens exist than the count read, so the count is a lower bound.
 */
public final class TokenStats {
    private final int withoutExpiry;
    private final boolean truncated;

    public TokenStats(int withoutExpiry, boolean truncated) {
        this.withoutExpiry = withoutExpiry;
        this.truncated = truncated;
    }

    public int getWithoutExpiry() {
        return withoutExpiry;
    }

    public boolean isTruncated() {
        return truncated;
    }
}
