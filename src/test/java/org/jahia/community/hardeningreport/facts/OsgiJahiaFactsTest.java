package org.jahia.community.hardeningreport.facts;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.osgi.framework.Bundle;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceReference;
import org.osgi.service.cm.Configuration;
import org.osgi.service.cm.ConfigurationAdmin;

import javax.jcr.Node;
import javax.jcr.NodeIterator;
import javax.jcr.Property;
import javax.jcr.RepositoryException;
import javax.jcr.query.Query;
import javax.jcr.query.QueryManager;
import javax.jcr.query.QueryResult;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Hashtable;
import java.util.Iterator;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The facts that need no repository. The lab test covers the sites, which need one. The token count runs here
 * on a query manager that gives prepared nodes.
 */
class OsgiJahiaFactsTest {
    private static final String GRAPHQL_CONFIG = "org.jahia.modules.graphql.provider.dxm.config.DXGraphQLConfig";
    private static final String SUDO_SERVICE = "org.jahia.community.sudo.elevation.ElevationService";
    private static final String MFA_DIRECTORY = "org.jahia.modules.upa.mfa.extensions.MfaFactorDirectory";

    private final ConfigurationAdmin configurationAdmin = mock(ConfigurationAdmin.class);
    private final BundleContext context = mock(BundleContext.class);
    private final OsgiJahiaFacts facts = new OsgiJahiaFacts() {
        @Override
        String rootUserName() {
            return "root";
        }
    };

    @BeforeEach
    void setUp() {
        facts.setConfigurationAdmin(configurationAdmin);
        facts.activate(context);
    }

    private static Bundle bundle(String symbolicName, int state) {
        Bundle bundle = mock(Bundle.class);
        when(bundle.getSymbolicName()).thenReturn(symbolicName);
        when(bundle.getState()).thenReturn(state);
        return bundle;
    }

    private void graphqlConfigService(Object service) {
        service(GRAPHQL_CONFIG, service);
    }

    private void service(String className, Object service) {
        ServiceReference<?> reference = mock(ServiceReference.class);
        doReturn(reference).when(context).getServiceReference(className);
        doReturn(service).when(context).getService(reference);
    }

    @Test
    void configurationGivesThePropertiesAsText() throws Exception {
        Hashtable<String, Object> properties = new Hashtable<>();
        properties.put("sshPort", 8101);
        Configuration configuration = mock(Configuration.class);
        when(configuration.getProperties()).thenReturn(properties);
        when(configurationAdmin.listConfigurations("(service.pid=org.apache.karaf.shell)"))
                .thenReturn(new Configuration[]{configuration});

        assertThat(facts.configuration("org.apache.karaf.shell")).hasValueSatisfying(
                config -> assertThat(config).containsEntry("sshPort", "8101"));
    }

    @Test
    void configurationIsEmptyWhenThereIsNone() throws Exception {
        when(configurationAdmin.listConfigurations(anyString())).thenReturn(null);

        assertThat(facts.configuration("absent")).isEmpty();
    }

    @Test
    void configurationIsEmptyOfPropertiesWhenTheConfigurationHasNone() throws Exception {
        Configuration configuration = mock(Configuration.class);
        when(configurationAdmin.listConfigurations(anyString())).thenReturn(new Configuration[]{configuration});

        assertThat(facts.configuration("new")).hasValueSatisfying(config -> assertThat(config).isEmpty());
    }

    @Test
    void anUnreadableConfigurationIsAFactsException() throws Exception {
        when(configurationAdmin.listConfigurations(anyString())).thenThrow(new IOException("disk"));

        assertThatThrownBy(() -> facts.configuration("any")).isInstanceOf(FactsException.class);
    }

    @Test
    void bundleStateTellsAbsentNotStartedAndStarted() {
        Bundle[] bundles = {bundle("stopped", Bundle.RESOLVED), bundle("started", Bundle.INSTALLED),
                bundle("started", Bundle.ACTIVE)};
        when(context.getBundles()).thenReturn(bundles);

        assertThat(facts.bundleState("absent")).isEqualTo(BundleState.ABSENT);
        assertThat(facts.bundleState("stopped")).isEqualTo(BundleState.NOT_STARTED);
        assertThat(facts.bundleState("started")).isEqualTo(BundleState.STARTED);
    }

    @Test
    void introspectionSettingIsReadFromTheGraphqlConfigurationService() {
        graphqlConfigService(new WithIntrospectionSetting(false));

        assertThat(facts.introspectionCheckEnabled()).contains(false);
        verify(context).ungetService(context.getServiceReference(GRAPHQL_CONFIG));
    }

    @Test
    void introspectionSettingIsEmptyOnAVersionWithoutTheSetting() {
        graphqlConfigService(new Object());

        assertThat(facts.introspectionCheckEnabled()).isEmpty();
    }

    @Test
    void introspectionSettingIsEmptyWithoutTheGraphqlProvider() {
        assertThat(facts.introspectionCheckEnabled()).isEmpty();
    }

    @Test
    void introspectionSettingIsEmptyWhenTheServiceIsGone() {
        graphqlConfigService(null);

        assertThat(facts.introspectionCheckEnabled()).isEmpty();
    }

    @Test
    void aFailureOfTheIntrospectionSettingIsAFactsException() {
        graphqlConfigService(new WithFailingSetting());

        assertThatThrownBy(facts::introspectionCheckEnabled).isInstanceOf(FactsException.class);
    }

    @Test
    void aFatalErrorOfTheJvmInsideTheCalledModuleIsThrownAgainAndNotWrapped() {
        graphqlConfigService(new WithFatalSetting());

        assertThatThrownBy(facts::introspectionCheckEnabled).isInstanceOf(OutOfMemoryError.class);
        verify(context).ungetService(context.getServiceReference(GRAPHQL_CONFIG));
    }

    @Test
    void anOrdinaryErrorInsideTheCalledModuleStaysAFactsException() {
        graphqlConfigService(new WithBrokenSetting());

        assertThatThrownBy(facts::introspectionCheckEnabled).isInstanceOf(FactsException.class)
                .hasRootCauseInstanceOf(AssertionError.class);
    }

    @Test
    void rootLoginStateIsReadFromTheSudoService() {
        service(SUDO_SERVICE, new SudoService(new RootLogin(true)));

        assertThat(facts.rootDirectLoginDenied()).contains(true);
        verify(context).ungetService(context.getServiceReference(SUDO_SERVICE));
    }

    @Test
    void rootLoginStateIsEmptyWithoutTheSudoService() {
        assertThat(facts.rootDirectLoginDenied()).isEmpty();
    }

    @Test
    void rootLoginStateIsEmptyOnAVersionWithAnotherApi() {
        service(SUDO_SERVICE, new Object());

        assertThat(facts.rootDirectLoginDenied()).isEmpty();
    }

    @Test
    void aSudoServiceWithNoRootLoginStateIsAFactsException() {
        service(SUDO_SERVICE, new SudoService(null));

        assertThatThrownBy(facts::rootDirectLoginDenied).isInstanceOf(FactsException.class);
    }

    @Test
    void rootFactorsAreReadFromTheMfaDirectoryForTheRootUserAndNoSite() {
        MfaDirectory directory = new MfaDirectory(List.of("totp"));
        service(MFA_DIRECTORY, directory);

        assertThat(facts.rootSecondFactors()).contains(List.of("totp"));
        assertThat(directory.askedUser).isEqualTo("root");
        assertThat(directory.askedSite).isNull();
    }

    @Test
    void rootFactorsAreEmptyWithoutTheMfaDirectory() {
        assertThat(facts.rootSecondFactors()).isEmpty();
    }

    @Test
    void aFailureOfTheMfaDirectoryIsAFactsException() {
        service(MFA_DIRECTORY, new MfaDirectory(null));

        assertThatThrownBy(facts::rootSecondFactors).isInstanceOf(FactsException.class);
    }

    private static Node token(Boolean active, boolean expires) throws RepositoryException {
        Node node = mock(Node.class);
        when(node.hasProperty("active")).thenReturn(active != null);
        if (active != null) {
            Property flag = mock(Property.class);
            when(flag.getBoolean()).thenReturn(active);
            when(node.getProperty("active")).thenReturn(flag);
        }
        when(node.hasProperty("expirationDate")).thenReturn(expires);
        return node;
    }

    private static QueryManager queryManagerThatFinds(List<Node> nodes) throws RepositoryException {
        Query query = mock(Query.class);
        QueryResult result = mock(QueryResult.class);
        when(result.getNodes()).thenReturn(new ListNodeIterator(nodes));
        when(query.execute()).thenReturn(result);
        QueryManager queryManager = mock(QueryManager.class);
        when(queryManager.createQuery(anyString(), anyString())).thenReturn(query);
        return queryManager;
    }

    @Test
    void theTokenSearchSelectsTheActiveTokensWithoutExpiryAndHasALimit() throws Exception {
        Query query = mock(Query.class);
        QueryResult result = mock(QueryResult.class);
        when(result.getNodes()).thenReturn(new ListNodeIterator(List.of()));
        when(query.execute()).thenReturn(result);
        QueryManager queryManager = mock(QueryManager.class);
        when(queryManager.createQuery(OsgiJahiaFacts.TOKEN_QUERY, Query.JCR_SQL2)).thenReturn(query);

        TokenStats stats = OsgiJahiaFacts.countTokens(queryManager);

        assertThat(OsgiJahiaFacts.TOKEN_QUERY).contains("[patnt:token]", "[expirationDate] IS NULL", "[active] IS NULL",
                "[active] = true");
        verify(query).setLimit(OsgiJahiaFacts.MAX_TOKENS + 1L);
        assertThat(stats.getWithoutExpiry()).isZero();
        assertThat(stats.isTruncated()).isFalse();
    }

    @Test
    void theTokenCountKeepsOnlyTheActiveTokensWithoutExpiry() throws Exception {
        List<Node> nodes = List.of(token(true, false), token(null, false), token(false, false), token(true, true));

        TokenStats stats = OsgiJahiaFacts.countTokens(queryManagerThatFinds(nodes));

        assertThat(stats.getWithoutExpiry()).isEqualTo(2);
        assertThat(stats.isTruncated()).isFalse();
    }

    @Test
    void manyInactiveTokensDoNotHideAnActiveTokenWithoutExpiry() throws Exception {
        List<Node> nodes = new ArrayList<>(Collections.nCopies(OsgiJahiaFacts.MAX_TOKENS - 1, token(false, false)));
        nodes.add(token(true, false));

        TokenStats stats = OsgiJahiaFacts.countTokens(queryManagerThatFinds(nodes));

        assertThat(stats.getWithoutExpiry()).isEqualTo(1);
        assertThat(stats.isTruncated()).isFalse();
    }

    @Test
    void theTokenCountSaysWhenInactiveTokensFillTheLimit() throws Exception {
        List<Node> nodes = new ArrayList<>(Collections.nCopies(OsgiJahiaFacts.MAX_TOKENS, token(false, false)));
        nodes.add(token(true, false));

        TokenStats stats = OsgiJahiaFacts.countTokens(queryManagerThatFinds(nodes));

        assertThat(stats.getWithoutExpiry()).isZero();
        assertThat(stats.isTruncated()).isTrue();
    }

    @Test
    void theTokenCountIsALowerBoundWhenMoreTokensThanTheLimitHaveNoExpiry() throws Exception {
        List<Node> nodes = Collections.nCopies(OsgiJahiaFacts.MAX_TOKENS + 1, token(true, false));

        TokenStats stats = OsgiJahiaFacts.countTokens(queryManagerThatFinds(nodes));

        assertThat(stats.getWithoutExpiry()).isEqualTo(OsgiJahiaFacts.MAX_TOKENS);
        assertThat(stats.isTruncated()).isTrue();
    }

    /** The nodes of a query result, in the order of a list. */
    private static final class ListNodeIterator implements NodeIterator {
        private final Iterator<Node> nodes;
        private final long size;
        private long position;

        ListNodeIterator(List<Node> nodes) {
            this.nodes = nodes.iterator();
            this.size = nodes.size();
        }

        @Override
        public Node nextNode() {
            position++;
            return nodes.next();
        }

        @Override
        public void skip(long skipNum) {
            for (long i = 0; i < skipNum; i++) {
                nextNode();
            }
        }

        @Override
        public long getSize() {
            return size;
        }

        @Override
        public long getPosition() {
            return position;
        }

        @Override
        public boolean hasNext() {
            return nodes.hasNext();
        }

        @Override
        public Object next() {
            return nextNode();
        }
    }

    /** The shape of the ElevationService of jahia-sudo that the reader calls by name. */
    public static final class SudoService {
        private final RootLogin rootLogin;

        SudoService(RootLogin rootLogin) {
            this.rootLogin = rootLogin;
        }

        public RootLogin getRootLogin() {
            return rootLogin;
        }
    }

    public static final class RootLogin {
        private final boolean denied;

        RootLogin(boolean denied) {
            this.denied = denied;
        }

        public boolean isDenied() {
            return denied;
        }
    }

    /** The shape of the MfaFactorDirectory of the MFA modules that the reader calls by name. */
    public static final class MfaDirectory {
        private final List<String> factors;
        String askedUser;
        String askedSite = "unset";

        MfaDirectory(List<String> factors) {
            this.factors = factors;
        }

        public List<String> configuredFactorsForUser(String userId, String siteKey) {
            askedUser = userId;
            askedSite = siteKey;
            if (factors == null) {
                throw new IllegalStateException("repository down");
            }
            return factors;
        }
    }

    /** The shape of DXGraphQLConfig that the reader calls by name. */
    public static final class WithIntrospectionSetting {
        private final boolean enabled;

        WithIntrospectionSetting(boolean enabled) {
            this.enabled = enabled;
        }

        public boolean isIntrospectionCheckEnabled() {
            return enabled;
        }
    }

    public static final class WithFailingSetting {
        public boolean isIntrospectionCheckEnabled() {
            throw new IllegalStateException("not ready");
        }
    }

    public static final class WithFatalSetting {
        public boolean isIntrospectionCheckEnabled() {
            throw new OutOfMemoryError("simulated");
        }
    }

    public static final class WithBrokenSetting {
        public boolean isIntrospectionCheckEnabled() {
            throw new AssertionError("broken");
        }
    }
}
