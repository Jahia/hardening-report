package org.jahia.community.hardeningreport.model;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/** The immutable results of every enabled check, computed on one node at one time. */
public final class HardeningReport {
    private final Instant checkedAt;
    private final List<CheckOutcome> outcomes;

    public HardeningReport(Instant checkedAt, List<CheckOutcome> outcomes) {
        this.checkedAt = checkedAt;
        this.outcomes = Collections.unmodifiableList(List.copyOf(outcomes));
    }

    public Instant getCheckedAt() {
        return checkedAt;
    }

    public List<CheckOutcome> getOutcomes() {
        return outcomes;
    }

    public Optional<CheckOutcome> find(String checkId) {
        return outcomes.stream().filter(o -> o.getId().equals(checkId)).findFirst();
    }
}
