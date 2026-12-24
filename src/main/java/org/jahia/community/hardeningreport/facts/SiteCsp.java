package org.jahia.community.hardeningreport.facts;

/** The Content Security Policy settings of one site. */
public final class SiteCsp {
    private final String siteKey;
    private final boolean moduleEnabled;
    private final boolean policySet;
    private final boolean reportOnly;

    public SiteCsp(String siteKey, boolean moduleEnabled, boolean policySet, boolean reportOnly) {
        this.siteKey = siteKey;
        this.moduleEnabled = moduleEnabled;
        this.policySet = policySet;
        this.reportOnly = reportOnly;
    }

    public String getSiteKey() {
        return siteKey;
    }

    public boolean isModuleEnabled() {
        return moduleEnabled;
    }

    public boolean isPolicySet() {
        return policySet;
    }

    public boolean isReportOnly() {
        return reportOnly;
    }

    /** @return true when the site sends a policy that the browser enforces */
    public boolean isEnforced() {
        return moduleEnabled && policySet && !reportOnly;
    }
}
