package org.jahia.community.hardeningreport.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import org.jahia.community.hardeningreport.checks.Checks;
import org.jahia.community.hardeningreport.service.ReportSettings;

import java.util.List;
import java.util.stream.Collectors;

/** The settings as the module applies them. An invalid value of the configuration shows here as its default. */
@GraphQLName("HardeningSettings")
@GraphQLDescription("The settings that the report and the probes use on the node that answers")
public class GqlHardeningSettings {
    private final ReportSettings settings;

    public GqlHardeningSettings(ReportSettings settings) {
        this.settings = settings;
    }

    @GraphQLField
    @GraphQLDescription("Seconds that the probes and the report reuse a report before the checks run again")
    public long getCacheTtl() {
        return settings.getCacheTtl().getSeconds();
    }

    @GraphQLField
    @GraphQLDescription("The highest health that the probes report: GREEN, YELLOW or RED")
    public String getMaxHealth() {
        return settings.getMaxHealthName();
    }

    @GraphQLField
    @GraphQLDescription("The symbolic names of the modules that a production server must not run")
    public List<String> getRiskyModules() {
        return settings.getRiskyModules();
    }

    @GraphQLField
    @GraphQLDescription("The ids of the disabledChecks setting, sorted, with the ids that are no check ids")
    public List<String> getDisabledChecks() {
        return settings.getDisabledChecks().stream().sorted().collect(Collectors.toList());
    }

    @GraphQLField
    @GraphQLDescription("The ids of the disabledChecks setting that are no check ids, sorted. They disable nothing.")
    public List<String> getUnknownCheckIds() {
        return ReportSettings.unknownCheckIds(settings.getDisabledChecks());
    }

    @GraphQLField
    @GraphQLDescription("Every check of the module in the order of the report, the disabled checks too")
    public List<GqlHardeningCheckSetting> getChecks() {
        return Checks.all(settings.getRiskyModules()).stream()
                .map(check -> new GqlHardeningCheckSetting(check, !settings.getDisabledChecks().contains(check.id())))
                .collect(Collectors.toList());
    }
}
