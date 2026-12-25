package org.jahia.community.hardeningreport;

import org.jahia.community.hardeningreport.facts.BundleState;
import org.jahia.community.hardeningreport.facts.FactsException;
import org.jahia.community.hardeningreport.facts.JahiaFacts;
import org.jahia.community.hardeningreport.facts.SiteCsp;
import org.jahia.community.hardeningreport.facts.TokenStats;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** A Jahia with the secure defaults of 8.2.3.12, which each test then changes. */
public class FakeFacts implements JahiaFacts {
    public String operatingMode = "production";
    public boolean cluster = false;
    public final Map<String, Map<String, String>> configurations = new HashMap<>();
    public final Map<String, BundleState> bundles = new HashMap<>();
    public Optional<Boolean> introspectionCheck = Optional.of(true);
    public boolean httpOnly = true;
    public boolean secureForced = false;
    public final List<SiteCsp> sites = new ArrayList<>();
    public TokenStats tokens = new TokenStats(0, false);
    public Optional<Boolean> rootLoginDenied = Optional.empty();
    public Optional<List<String>> rootFactors = Optional.empty();
    public boolean failing = false;
    /** The cause of the exception that an unreadable configuration throws. */
    public Throwable failureCause;
    /** Thrown by the introspection reading, as a class of another module that changed would do. */
    public Error introspectionFailure;

    public FakeFacts() {
        bundles.put("jahia-csrf-guard", BundleState.STARTED);
        bundles.put("content-security-policy", BundleState.STARTED);
        bundles.put("personal-api-tokens", BundleState.STARTED);
    }

    public FakeFacts config(String pid, String key, String value) {
        configurations.computeIfAbsent(pid, p -> new HashMap<>()).put(key, value);
        return this;
    }

    @Override
    public String operatingMode() {
        return operatingMode;
    }

    @Override
    public boolean clusterActivated() {
        return cluster;
    }

    @Override
    public Optional<Map<String, String>> configuration(String pid) {
        if (failing) {
            throw new FactsException("unreadable", failureCause);
        }
        return Optional.ofNullable(configurations.get(pid));
    }

    @Override
    public BundleState bundleState(String symbolicName) {
        return bundles.getOrDefault(symbolicName, BundleState.ABSENT);
    }

    @Override
    public Optional<Boolean> introspectionCheckEnabled() {
        if (introspectionFailure != null) {
            throw introspectionFailure;
        }
        return introspectionCheck;
    }

    @Override
    public boolean sessionCookieHttpOnly() {
        return httpOnly;
    }

    @Override
    public boolean sessionCookieSecureForced() {
        return secureForced;
    }

    @Override
    public List<SiteCsp> siteCsps() {
        return sites;
    }

    @Override
    public Optional<Boolean> rootDirectLoginDenied() {
        return rootLoginDenied;
    }

    @Override
    public Optional<List<String>> rootSecondFactors() {
        return rootFactors;
    }

    @Override
    public TokenStats tokenStats() {
        return tokens;
    }
}
