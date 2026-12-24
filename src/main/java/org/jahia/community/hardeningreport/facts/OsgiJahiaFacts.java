package org.jahia.community.hardeningreport.facts;

import org.jahia.bin.listeners.JahiaContextLoaderListener;
import org.jahia.services.content.JCRNodeWrapper;
import org.jahia.services.content.JCRSessionWrapper;
import org.jahia.services.content.JCRTemplate;
import org.jahia.services.content.decorator.JCRSiteNode;
import org.jahia.services.sites.JahiaSitesService;
import org.jahia.services.usermanager.JahiaUserManagerService;
import org.jahia.settings.SettingsBean;
import org.osgi.framework.Bundle;
import org.osgi.framework.BundleContext;
import org.osgi.framework.InvalidSyntaxException;
import org.osgi.framework.ServiceReference;
import org.osgi.service.cm.Configuration;
import org.osgi.service.cm.ConfigurationAdmin;
import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;

import javax.jcr.NodeIterator;
import javax.jcr.RepositoryException;
import javax.jcr.query.Query;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Dictionary;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Reads the facts from the running Jahia. Every method only reads: no method writes a configuration, a node or
 * a file.
 */
@Component(service = JahiaFacts.class, immediate = true)
public class OsgiJahiaFacts implements JahiaFacts {
    /** A class of graphql-dxm-provider, read by name: its method below does not exist in every version. */
    private static final String GRAPHQL_CONFIG_SERVICE = "org.jahia.modules.graphql.provider.dxm.config.DXGraphQLConfig";
    private static final String INTROSPECTION_METHOD = "isIntrospectionCheckEnabled";
    /** The service of jahia-sudo that gives the direct login of root that applies now. */
    private static final String SUDO_SERVICE = "org.jahia.community.sudo.elevation.ElevationService";
    /** The service of mfa-factors-extensions that knows the factors of each user. */
    private static final String MFA_DIRECTORY_SERVICE = "org.jahia.modules.upa.mfa.extensions.MfaFactorDirectory";
    private static final String CSP_MODULE = "content-security-policy";
    private static final String SYSTEM_SITE = "systemsite";
    private static final String LIVE_WORKSPACE = "live";
    /** The token count stops here, so a server with many tokens keeps a fast check. */
    static final int MAX_TOKENS = 1000;

    private ConfigurationAdmin configurationAdmin;
    private BundleContext bundleContext;

    @Reference
    public void setConfigurationAdmin(ConfigurationAdmin configurationAdmin) {
        this.configurationAdmin = configurationAdmin;
    }

    @Activate
    public void activate(BundleContext context) {
        this.bundleContext = context;
    }

    @Override
    public String operatingMode() {
        return SettingsBean.getInstance().getOperatingMode();
    }

    @Override
    public boolean clusterActivated() {
        return SettingsBean.getInstance().isClusterActivated();
    }

    @Override
    public Optional<Map<String, String>> configuration(String pid) {
        return list("(service.pid=" + pid + ")").stream().findFirst();
    }

    /** @param filter an LDAP filter built from a constant of a check, never from a request */
    private List<Map<String, String>> list(String filter) {
        try {
            Configuration[] configurations = configurationAdmin.listConfigurations(filter);
            if (configurations == null) {
                return Collections.emptyList();
            }
            List<Map<String, String>> result = new ArrayList<>();
            for (Configuration configuration : configurations) {
                result.add(toMap(configuration.getProperties()));
            }
            return result;
        } catch (IOException | InvalidSyntaxException e) {
            throw new FactsException("Cannot read the OSGi configurations " + filter, e);
        }
    }

    private static Map<String, String> toMap(Dictionary<String, Object> properties) {
        Map<String, String> map = new HashMap<>();
        if (properties != null) {
            for (String key : Collections.list(properties.keys())) {
                map.put(key, String.valueOf(properties.get(key)));
            }
        }
        return map;
    }

    @Override
    public BundleState bundleState(String symbolicName) {
        BundleState state = BundleState.ABSENT;
        for (Bundle bundle : bundleContext.getBundles()) {
            if (symbolicName.equals(bundle.getSymbolicName())) {
                if (bundle.getState() == Bundle.ACTIVE) {
                    return BundleState.STARTED;
                }
                state = BundleState.NOT_STARTED;
            }
        }
        return state;
    }

    @Override
    public Optional<Boolean> introspectionCheckEnabled() {
        return callService(GRAPHQL_CONFIG_SERVICE, "the GraphQL introspection setting",
                config -> (Boolean) config.getClass().getMethod(INTROSPECTION_METHOD).invoke(config));
    }

    @Override
    public Optional<Boolean> rootDirectLoginDenied() {
        return callService(SUDO_SERVICE, "the root login state of jahia-sudo", service -> {
            Object rootLogin = service.getClass().getMethod("getRootLogin").invoke(service);
            if (rootLogin == null) {
                throw new IllegalStateException("jahia-sudo gave no root login state");
            }
            return (Boolean) rootLogin.getClass().getMethod("isDenied").invoke(rootLogin);
        });
    }

    @Override
    public Optional<List<String>> rootSecondFactors() {
        String root = rootUserName();
        return callService(MFA_DIRECTORY_SERVICE, "the second factors of the root account", directory -> {
            // no site: the factors that root has set up, whatever the site
            Object factors = directory.getClass().getMethod("configuredFactorsForUser", String.class, String.class)
                    .invoke(directory, root, null);
            List<String> types = new ArrayList<>();
            for (Object factor : (Collection<?>) factors) {
                types.add(String.valueOf(factor));
            }
            return Collections.unmodifiableList(types);
        });
    }

    /** @return the name of the root account, which the MFA modules use as its identifier */
    String rootUserName() {
        return JahiaUserManagerService.getInstance().getRootUserName();
    }

    /**
     * Calls a service of another module by the name of its class, so that this module needs neither the other
     * module nor its packages.
     *
     * @return the answer, empty when the service is not there or when its version has no such method
     */
    private <T> Optional<T> callService(String className, String what, ServiceCall<T> call) {
        ServiceReference<?> reference = bundleContext.getServiceReference(className);
        if (reference == null) {
            return Optional.empty();
        }
        try {
            Object service = bundleContext.getService(reference);
            if (service == null) {
                return Optional.empty();
            }
            return Optional.of(call.on(service));
        } catch (NoSuchMethodException e) {
            return Optional.empty();
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new FactsException("Cannot read " + what, e);
        } finally {
            bundleContext.ungetService(reference);
        }
    }

    @FunctionalInterface
    private interface ServiceCall<T> {
        T on(Object service) throws ReflectiveOperationException;
    }

    @Override
    public boolean sessionCookieHttpOnly() {
        return JahiaContextLoaderListener.getServletContext().getSessionCookieConfig().isHttpOnly();
    }

    @Override
    public boolean sessionCookieSecureForced() {
        return JahiaContextLoaderListener.getServletContext().getSessionCookieConfig().isSecure();
    }

    /**
     * Reads the live workspace, because content-security-policy reads the policy of a live page there. The policy
     * of a single page, which overrides the policy of its site, is not read.
     */
    @Override
    public List<SiteCsp> siteCsps() {
        try {
            return JCRTemplate.getInstance().doExecuteWithSystemSessionAsUser(null, LIVE_WORKSPACE, null, this::readSites);
        } catch (RepositoryException e) {
            throw new FactsException("Cannot read the sites", e);
        }
    }

    private List<SiteCsp> readSites(JCRSessionWrapper session) throws RepositoryException {
        List<SiteCsp> sites = new ArrayList<>();
        for (JCRSiteNode site : JahiaSitesService.getInstance().getSitesNodeList(session)) {
            if (SYSTEM_SITE.equals(site.getSiteKey())) {
                continue;
            }
            boolean policySet = site.hasProperty("policy") && !site.getProperty("policy").getString().trim().isEmpty();
            boolean reportOnly = site.hasProperty("cspReportOnly") && site.getProperty("cspReportOnly").getBoolean();
            sites.add(new SiteCsp(site.getSiteKey(), site.getInstalledModules().contains(CSP_MODULE), policySet, reportOnly));
        }
        return sites;
    }

    /** Reads the default workspace: personal-api-tokens keeps the tokens out of the live workspace. */
    @Override
    public TokenStats tokenStats() {
        try {
            return JCRTemplate.getInstance().doExecuteWithSystemSession(OsgiJahiaFacts::countTokens);
        } catch (RepositoryException e) {
            throw new FactsException("Cannot read the personal API tokens", e);
        }
    }

    private static TokenStats countTokens(JCRSessionWrapper session) throws RepositoryException {
        Query query = session.getWorkspace().getQueryManager().createQuery("SELECT * FROM [patnt:token]", Query.JCR_SQL2);
        query.setLimit(MAX_TOKENS + 1L);
        int active = 0;
        int withoutExpiry = 0;
        boolean truncated = false;
        NodeIterator nodes = query.execute().getNodes();
        while (nodes.hasNext()) {
            JCRNodeWrapper token = (JCRNodeWrapper) nodes.nextNode();
            if (token.hasProperty("active") && !token.getProperty("active").getBoolean()) {
                continue;
            }
            if (active == MAX_TOKENS) {
                truncated = true;
                break;
            }
            active++;
            if (!token.hasProperty("expirationDate")) {
                withoutExpiry++;
            }
        }
        return new TokenStats(active, withoutExpiry, truncated);
    }
}
