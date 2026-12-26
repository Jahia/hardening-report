package org.jahia.community.hardeningreport.graphql;

import graphql.annotations.annotationTypes.GraphQLDescription;
import graphql.annotations.annotationTypes.GraphQLField;
import graphql.annotations.annotationTypes.GraphQLName;
import graphql.annotations.annotationTypes.GraphQLTypeExtension;
import org.jahia.community.hardeningreport.service.HardeningReportService;
import org.jahia.modules.graphql.provider.dxm.admin.GqlJahiaAdminQuery;
import org.jahia.osgi.BundleUtils;

/** Adds the hardening report under admin.jahia, whose permission it inherits. It is the only field of the module. */
@GraphQLTypeExtension(GqlJahiaAdminQuery.class)
@GraphQLDescription("Hardening report")
public class HardeningReportQueryExtension {

    public HardeningReportQueryExtension(GqlJahiaAdminQuery admin) {
        // graphql-java-annotations passes the extended object, which the report does not need.
    }

    @GraphQLField
    @GraphQLName("hardeningReport")
    @GraphQLDescription("The checks of the security configuration of this Jahia node, each with its severity, its "
            + "status and its fix. The module itself changes nothing. The RootSecondFactor check calls the MFA "
            + "modules, which can then write their own record of the root account once. The settings field gives the "
            + "settings of the module and does not run the checks.")
    public GqlHardeningReport getHardeningReport(
            @GraphQLName("refresh") @GraphQLDescription("Run the checks now instead of reusing the last report. A "
                    + "report less than one second old is reused in every case. False when omitted.") Boolean refresh) {
        HardeningReportService service = BundleUtils.getOsgiService(HardeningReportService.class, null);
        if (service == null) {
            throw new IllegalStateException("The hardening report service is not available");
        }
        boolean runNow = Boolean.TRUE.equals(refresh);
        return new GqlHardeningReport(() -> service.getReport(runNow), service.getSettings());
    }
}
