package org.jahia.community.hardeningreport.graphql;

import org.jahia.modules.graphql.provider.dxm.DXGraphQLExtensionsProvider;
import org.osgi.service.component.annotations.Component;

/**
 * Registers the GraphQL extension of this bundle with the GraphQL provider, which finds each class annotated
 * with {@code @GraphQLTypeExtension} by a scan of the bundle.
 */
@Component(service = DXGraphQLExtensionsProvider.class, immediate = true)
public class HardeningReportGraphQLExtensionsProvider implements DXGraphQLExtensionsProvider {
}
