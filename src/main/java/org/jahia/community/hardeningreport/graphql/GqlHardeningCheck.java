package org.jahia.community.hardeningreport.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import org.jahia.community.hardeningreport.model.CheckOutcome;
import org.jahia.community.hardeningreport.probes.HardeningProbe;

@GraphQLName("HardeningCheck")
@GraphQLDescription("The result of one check of the security configuration")
public class GqlHardeningCheck {
    private final CheckOutcome outcome;

    public GqlHardeningCheck(CheckOutcome outcome) {
        this.outcome = outcome;
    }

    @GraphQLField
    @GraphQLDescription("The id of the check, which the disabledChecks setting takes")
    public String getId() {
        return outcome.getId();
    }

    @GraphQLField
    @GraphQLDescription("The name of the probe of this check in Server Availability Manager")
    public String getProbe() {
        return HardeningProbe.NAME_PREFIX + outcome.getId();
    }

    @GraphQLField
    @GraphQLDescription("LOW, MEDIUM, HIGH or CRITICAL")
    public String getSeverity() {
        return outcome.getSeverity().name();
    }

    @GraphQLField
    @GraphQLDescription("PASS, WARN, FAIL, UNKNOWN when this Jahia cannot tell, or ERROR when the check failed to run")
    public String getStatus() {
        return outcome.getResult().getStatus().name();
    }

    @GraphQLField
    @GraphQLDescription("What the check verifies")
    public String getDescription() {
        return outcome.getDescription();
    }

    @GraphQLField
    @GraphQLDescription("What the check saw")
    public String getMessage() {
        return outcome.getResult().getMessage();
    }

    @GraphQLField
    @GraphQLDescription("What to do: the fix of a WARN or a FAIL, where to find the cause of an ERROR, empty otherwise")
    public String getRemediation() {
        return outcome.getResult().getRemediation();
    }
}
