package org.jahia.community.hardeningreport.checks;

import org.jahia.community.hardeningreport.facts.JahiaFacts;
import org.jahia.community.hardeningreport.model.CheckResult;
import org.jahia.community.hardeningreport.model.Severity;

import java.util.Optional;

public final class GraphqlIntrospectionCheck implements HardeningCheck {

    @Override
    public String id() {
        return "GraphqlIntrospection";
    }

    @Override
    public Severity severity() {
        return Severity.MEDIUM;
    }

    @Override
    public String description() {
        return "Checks that GraphQL introspection requires a permission";
    }

    @Override
    public CheckResult evaluate(JahiaFacts facts) {
        Optional<Boolean> enabled = facts.introspectionCheckEnabled();
        if (enabled.isEmpty()) {
            return CheckResult.unknown("This version of graphql-dxm-provider does not give the introspection setting.");
        }
        if (!enabled.get()) {
            return CheckResult.fail("The introspection permission check is off: every visitor can read the GraphQL "
                    + "schema.", "Remove introspectionCheckEnabled=false from the "
                    + "org.jahia.modules.graphql.provider-*.cfg files of karaf/etc.");
        }
        return CheckResult.pass("Introspection requires the developerToolsAccess permission.");
    }
}
