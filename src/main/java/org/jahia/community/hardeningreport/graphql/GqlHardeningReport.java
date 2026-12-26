package org.jahia.community.hardeningreport.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import org.jahia.community.hardeningreport.model.HardeningReport;
import org.jahia.community.hardeningreport.service.ReportSettings;

import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;

@GraphQLName("HardeningReport")
@GraphQLDescription("The results of the checks of the security configuration, computed on the node that answers")
public class GqlHardeningReport {
    private final Supplier<HardeningReport> source;
    private final ReportSettings settings;
    private HardeningReport report;

    /**
     * @param source   gives the report. It is called once at most, and only for a field that shows the report, so
     *                 that a reading of the settings alone does not run the checks.
     * @param settings the settings that the module applies now
     */
    public GqlHardeningReport(Supplier<HardeningReport> source, ReportSettings settings) {
        this.source = source;
        this.settings = settings;
    }

    private synchronized HardeningReport report() {
        if (report == null) {
            report = source.get();
        }
        return report;
    }

    @GraphQLField
    @GraphQLDescription("When the checks ran, as an ISO-8601 time in UTC")
    public String getCheckedAt() {
        return report().getCheckedAt().toString();
    }

    @GraphQLField
    @GraphQLDescription("One result for each enabled check")
    public List<GqlHardeningCheck> getChecks() {
        return report().getOutcomes().stream().map(GqlHardeningCheck::new).collect(Collectors.toList());
    }

    @GraphQLField
    @GraphQLDescription("The settings that the module applies, and every check of the module. This field does not run the checks.")
    public GqlHardeningSettings getSettings() {
        return new GqlHardeningSettings(settings);
    }
}
