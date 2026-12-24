package org.jahia.community.hardeningreport.facts;

/** Counts of the active personal API tokens. The count stops at a limit, and truncated then says so. */
public final class TokenStats {
    private final int active;
    private final int withoutExpiry;
    private final boolean truncated;

    public TokenStats(int active, int withoutExpiry, boolean truncated) {
        this.active = active;
        this.withoutExpiry = withoutExpiry;
        this.truncated = truncated;
    }

    public int getActive() {
        return active;
    }

    public int getWithoutExpiry() {
        return withoutExpiry;
    }

    public boolean isTruncated() {
        return truncated;
    }
}
