package org.jahia.community.hardeningreport.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import org.jahia.community.hardeningreport.checks.HardeningCheck;

@GraphQLName("HardeningCheckSetting")
@GraphQLDescription("One check of the module, and whether the settings let it run")
public class GqlHardeningCheckSetting {
    private final HardeningCheck check;
    private final boolean enabled;

    public GqlHardeningCheckSetting(HardeningCheck check, boolean enabled) {
        this.check = check;
        this.enabled = enabled;
    }

    @GraphQLField
    @GraphQLDescription("The id of the check, which the disabledChecks setting takes")
    public String getId() {
        return check.id();
    }

    @GraphQLField
    @GraphQLDescription("LOW, MEDIUM, HIGH or CRITICAL")
    public String getSeverity() {
        return check.severity().name();
    }

    @GraphQLField
    @GraphQLDescription("What the check verifies")
    public String getDescription() {
        return check.description();
    }

    @GraphQLField
    @GraphQLDescription("False when the disabledChecks setting holds the id of the check")
    public boolean isEnabled() {
        return enabled;
    }
}
