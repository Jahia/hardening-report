package org.jahia.community.hardeningreport.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import org.jahia.community.hardeningreport.model.HardeningReport;

import java.util.List;
import java.util.stream.Collectors;

@GraphQLName("HardeningReport")
@GraphQLDescription("The results of the checks of the security configuration, computed on the node that answers")
public class GqlHardeningReport {
    private final HardeningReport report;

    public GqlHardeningReport(HardeningReport report) {
        this.report = report;
    }

    @GraphQLField
    @GraphQLDescription("When the checks ran, as an ISO-8601 time in UTC")
    public String getCheckedAt() {
        return report.getCheckedAt().toString();
    }

    @GraphQLField
    @GraphQLDescription("One result for each enabled check")
    public List<GqlHardeningCheck> getChecks() {
        return report.getOutcomes().stream().map(GqlHardeningCheck::new).collect(Collectors.toList());
    }
}
