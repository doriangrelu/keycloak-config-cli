/*-
 * ---license-start
 * keycloak-config-cli
 * ---
 * Copyright (C) 2017 - 2026 keycloak-config-cli contributors
 * ---
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 * ---license-end
 */

package io.github.doriangrelu.keycloak.config.infrastructure.source.definition;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.doriangrelu.keycloak.config.domain.definition.ClientFlows;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ComparableKeys;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ComparableValue;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ElementDiff;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ElementRef;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyValue;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ComparableKeyViewsTest {

    private static final String REALM = "realm: demo\n";

    @TempDir
    Path root;

    private Path folder;
    private RealmDefinitionFiles files;

    @BeforeEach
    void setUp() throws IOException {
        this.folder = Files.createDirectories(this.root.resolve("demo"));
        this.files = new RealmDefinitionFiles(this.root);
    }

    private void write(final String name, final String content) throws IOException {
        Files.writeString(this.folder.resolve(name), content, StandardCharsets.UTF_8);
    }

    private static KeyPath key(final String path) {
        return KeyPath.parse(path);
    }

    private Map<KeyPath, ComparableValue> inFiles(final ElementRef ref, final Map<String, String> values) {
        return this.files.comparableKeys("demo", ref, values).orElseThrow().values();
    }

    private Map<KeyPath, ComparableValue> inDocument(final String document, final ElementRef ref) {
        return this.files.comparableKeys(document, ref).orElseThrow().values();
    }

    private static ComparableValue scalar(final String value) {
        return new ComparableValue.Scalar(value);
    }

    @Test
    void aClientOfTheFilesIsFlattenedLikeTheRules() throws IOException {
        write(
                "20-clients.yaml",
                REALM + "clients:\n  - clientId: shop\n    enabled: true\n    attributes:\n"
                        + "      pkce.code.challenge.method: S256\n    redirectUris:\n      - https://shop/*\n"
                        + "    protocolMappers:\n      - name: audience\n        protocol: openid-connect\n");

        Map<KeyPath, ComparableValue> keys = inFiles(ElementRef.client("shop"), Map.of());

        // The paths of the rules, without the objects themselves, which have no value to compare, and without the
        // flows the rules give their default value: a flow is compared only when it is written
        Set<KeyPath> rules = this.files.elementKeys("demo").values().iterator().next().values().entrySet().stream()
                .filter(entry -> !(entry.getValue() instanceof KeyValue.Shapeless)
                        || entry.getKey().equals(key("protocolMappers")))
                .map(Map.Entry::getKey)
                .filter(path -> !ClientFlows.KEYS.contains(path.toString()))
                .collect(Collectors.toSet());
        assertThat(keys.keySet()).isEqualTo(rules);
        assertThat(keys)
                .containsEntry(key("clientId"), scalar("shop"))
                .containsEntry(key("enabled"), scalar("true"))
                .containsEntry(key("attributes.\"pkce.code.challenge.method\""), scalar("S256"))
                .doesNotContainKey(key("publicClient"))
                .doesNotContainKey(key("attributes"));
        assertThat(keys.get(key("protocolMappers"))).isInstanceOf(ComparableValue.Block.class);
    }

    @Test
    void placeholdersAreRendered() throws IOException {
        write(
                "20-clients.yaml",
                REALM + "clients:\n  - clientId: \"{{env}}-shop\"\n    rootUrl: \"{{appUrl}}\"\n"
                        + "    description: \"{{text:the shop}}\"\n    redirectUris:\n      - \"{{appUrl}}/*\"\n");

        Map<KeyPath, ComparableValue> keys =
                inFiles(ElementRef.client("dev-shop"), Map.of("env", "dev", "appUrl", "https://shop"));

        assertThat(keys)
                .containsEntry(key("clientId"), scalar("dev-shop"))
                .containsEntry(key("rootUrl"), scalar("https://shop"))
                .containsEntry(key("description"), scalar("the shop"))
                .containsEntry(key("redirectUris"), new ComparableValue.Values(List.of("https://shop/*"), false));
    }

    @Test
    void aPlaceholderWithoutValueIsUnresolved() throws IOException {
        write(
                "20-clients.yaml",
                REALM + "clients:\n  - clientId: shop\n    rootUrl: \"{{appUrl}}\"\n"
                        + "    redirectUris:\n      - \"{{baseUrl}}/*\"\n");

        Map<KeyPath, ComparableValue> keys = inFiles(ElementRef.client("shop"), Map.of());

        assertThat(keys)
                .containsEntry(key("rootUrl"), new ComparableValue.Unresolved("appUrl"))
                .containsEntry(key("redirectUris"), new ComparableValue.Unresolved("baseUrl"));
    }

    @Test
    void aSecretKeyIsSecret() throws IOException {
        write("00-realm.yaml", REALM + "smtpServer:\n  host: mail.example.org\n  password: \"{{smtpPassword}}\"\n");
        write(
                "20-clients.yaml",
                REALM + "clients:\n  - clientId: shop\n    secret: \"{{shopSecret}}\"\n"
                        + "    config:\n      clientSecret: in-clear\n");

        Map<KeyPath, ComparableValue> client =
                inFiles(ElementRef.client("shop"), Map.of("shopSecret", "the-secret-value"));
        Map<KeyPath, ComparableValue> realm = inFiles(ElementRef.realm("demo"), Map.of());

        assertThat(client)
                .containsEntry(key("secret"), new ComparableValue.Secret())
                .containsEntry(key("config.clientSecret"), new ComparableValue.Secret());
        assertThat(realm)
                .containsEntry(key("smtpServer.password"), new ComparableValue.Secret())
                .containsEntry(key("smtpServer.host"), scalar("mail.example.org"));
        String document = "{\"realm\":\"demo\",\"smtpServer\":{\"password\":\"in-clear\"},"
                + "\"clients\":[{\"clientId\":\"shop\",\"secret\":\"in-clear\"}]}";
        assertThat(inDocument(document, ElementRef.client("shop")))
                .containsEntry(key("secret"), new ComparableValue.Secret());
        assertThat(inDocument(document, ElementRef.realm("demo")))
                .containsEntry(key("smtpServer.password"), new ComparableValue.Secret());
    }

    @Test
    void aSecretInABlockIsNeverInItsCanonicalForm() {
        String first = "{\"realm\":\"demo\",\"identityProviders\":[{\"alias\":\"google\","
                + "\"config\":{\"clientId\":\"abc\",\"clientSecret\":\"first-secret\"}}]}";
        String second = "{\"realm\":\"demo\",\"identityProviders\":[{\"alias\":\"google\","
                + "\"config\":{\"clientId\":\"abc\",\"clientSecret\":\"{{googleClientSecret}}\"}}]}";

        ComparableValue one = inDocument(first, ElementRef.realm("demo")).get(key("identityProviders"));
        ComparableValue other = inDocument(second, ElementRef.realm("demo")).get(key("identityProviders"));

        assertThat(one).isEqualTo(other);
        assertThat(one.toString()).doesNotContain("first-secret").doesNotContain("googleClientSecret");
    }

    @Test
    void aPlaceholderInTheDocumentIsSecret() {
        String document = "{\"realm\":\"demo\",\"clients\":[{\"clientId\":\"shop\","
                + "\"rootUrl\":\"{{shopUrl}}\",\"redirectUris\":[\"{{shopUrl}}/*\"]}]}";

        Map<KeyPath, ComparableValue> keys = inDocument(document, ElementRef.client("shop"));

        assertThat(keys)
                .containsEntry(key("rootUrl"), new ComparableValue.Secret())
                .containsEntry(key("redirectUris"), new ComparableValue.Secret());
    }

    @Test
    void protocolMappersAreABlockIndependentOfOrder() throws IOException {
        write(
                "20-clients.yaml",
                REALM + "clients:\n  - clientId: shop\n    protocolMappers:\n"
                        + "      - name: audience\n        protocol: openid-connect\n"
                        + "        config:\n          included.client.audience: shop\n"
                        + "      - name: groups\n        protocol: openid-connect\n");
        String reordered = "{\"realm\":\"demo\",\"clients\":[{\"clientId\":\"shop\",\"protocolMappers\":["
                + "{\"protocol\":\"openid-connect\",\"name\":\"groups\"},"
                + "{\"config\":{\"included.client.audience\":\"shop\"},\"protocol\":\"openid-connect\","
                + "\"name\":\"audience\"}]}]}";
        String changed =
                reordered.replace("\"included.client.audience\":\"shop\"", "\"included.client.audience\":\"x\"");

        ComparableValue files = inFiles(ElementRef.client("shop"), Map.of()).get(key("protocolMappers"));

        assertThat(files).isInstanceOf(ComparableValue.Block.class);
        assertThat(inDocument(reordered, ElementRef.client("shop")).get(key("protocolMappers")))
                .isEqualTo(files);
        assertThat(inDocument(changed, ElementRef.client("shop")).get(key("protocolMappers")))
                .isNotEqualTo(files);
    }

    /**
     * The default value the rules give a flow is not Keycloak's for every client (a client created without
     * {@code directAccessGrantsEnabled} has it off): a flow not written is not compared, on either side.
     */
    @Test
    void theFlowsNotWrittenAreNotCompared() throws IOException {
        write("20-clients.yaml", REALM + "clients:\n  - clientId: shop\n    publicClient: false\n");
        String document = "{\"realm\":\"demo\",\"clients\":[{\"clientId\":\"shop\",\"publicClient\":true}]}";

        Map<KeyPath, ComparableValue> files = inFiles(ElementRef.client("shop"), Map.of());
        Map<KeyPath, ComparableValue> keycloak = inDocument(document, ElementRef.client("shop"));

        assertThat(files)
                .containsEntry(key("publicClient"), scalar("false"))
                .doesNotContainKeys(
                        key("standardFlowEnabled"),
                        key("implicitFlowEnabled"),
                        key("directAccessGrantsEnabled"),
                        key("serviceAccountsEnabled"));
        assertThat(keycloak.keySet()).containsExactlyInAnyOrder(key("clientId"), key("publicClient"));
    }

    @Test
    void aTemplatedNameOfAnObjectIsRenderedToCompareItemByItem() throws IOException {
        write(
                "00-realm.yaml",
                REALM + "identityProviders:\n  - alias: \"{{env}}-google\"\n    providerId: google\n"
                        + "  - alias: \"{{region:eu}}-github\"\n    providerId: github\n");
        String document = "{\"realm\":\"demo\",\"identityProviders\":["
                + "{\"alias\":\"eu-github\",\"providerId\":\"github\"},"
                + "{\"alias\":\"dev-google\",\"providerId\":\"google\"}]}";

        ComparableValue files =
                inFiles(ElementRef.realm("demo"), Map.of("env", "dev")).get(key("identityProviders"));
        ComparableValue keycloak =
                inDocument(document, ElementRef.realm("demo")).get(key("identityProviders"));

        assertThat(files).isEqualTo(keycloak);
        assertThat(((ComparableValue.Block) files).items().orElseThrow())
                .isEqualTo(((ComparableValue.Block) keycloak).items().orElseThrow());
        assertThat(inFiles(ElementRef.realm("demo"), Map.of()).get(key("identityProviders")))
                .isEqualTo(new ComparableValue.Unresolved("env"));
    }

    @Test
    void aListOfNamedObjectsIsComparedItemByItem() {
        String document = "{\"realm\":\"demo\",\"authenticationFlows\":["
                + "{\"alias\":\"custom\",\"builtIn\":false},{\"alias\":\"browser\",\"builtIn\":true}],"
                + "\"requiredActions\":[{\"alias\":\"a\"},{\"priority\":2}]}";

        Map<KeyPath, ComparableValue> keycloak = inDocument(document, ElementRef.realm("demo"));

        ComparableValue.Block flows = (ComparableValue.Block) keycloak.get(key("authenticationFlows"));
        assertThat(flows.items()).isPresent();
        assertThat(flows.items().orElseThrow())
                .extracting(ComparableValue.Block.Item::canonical)
                .containsExactly(
                        "{\"alias\":\"browser\",\"builtIn\":\"true\"}", "{\"alias\":\"custom\",\"builtIn\":\"false\"}");
        assertThat(flows.canonical())
                .isEqualTo(
                        "[{\"alias\":\"browser\",\"builtIn\":\"true\"},{\"alias\":\"custom\",\"builtIn\":\"false\"}]");
        // an object without a name, an alias or a client id: the list is compared as a whole
        assertThat(((ComparableValue.Block) keycloak.get(key("requiredActions"))).items())
                .isEmpty();
    }

    @Test
    void redirectUrisAreUnordered() throws IOException {
        write(
                "20-clients.yaml",
                REALM + "clients:\n  - clientId: shop\n    redirectUris:\n      - https://a/*\n      - https://b/*\n"
                        + "    defaultClientScopes:\n      - profile\n");
        write(
                "30-roles.yaml",
                REALM + "roles:\n  realm:\n    - name: reader\n      attributes:\n        x:\n"
                        + "          - a\n          - b\n");
        String document = "{\"realm\":\"demo\",\"clients\":[{\"clientId\":\"shop\","
                + "\"redirectUris\":[\"https://b/*\",\"https://a/*\"],\"defaultClientScopes\":[\"profile\"]}]}";

        Map<KeyPath, ComparableValue> files = inFiles(ElementRef.client("shop"), Map.of());
        Map<KeyPath, ComparableValue> keycloak = inDocument(document, ElementRef.client("shop"));

        assertThat(files.get(key("redirectUris")))
                .isEqualTo(new ComparableValue.Values(List.of("https://a/*", "https://b/*"), false))
                .isEqualTo(keycloak.get(key("redirectUris")));
        assertThat(files.get(key("defaultClientScopes"))).isEqualTo(keycloak.get(key("defaultClientScopes")));
        assertThat(((ComparableValue.Values) files.get(key("defaultClientScopes"))).ordered())
                .isFalse();
        assertThat(inFiles(ElementRef.realmRole("reader"), Map.of()).get(key("attributes.x")))
                .isEqualTo(new ComparableValue.Values(List.of("a", "b"), true));
    }

    @Test
    void aRealmRoleAndAClientRoleAreFound() throws IOException {
        write(
                "30-roles.yaml",
                REALM + "roles:\n  realm:\n    - name: reader\n      description: Reads\n"
                        + "  client:\n    shop:\n      - name: reader\n        description: Reads the shop\n");
        String document = "{\"realm\":\"demo\",\"roles\":{\"realm\":[{\"name\":\"reader\",\"description\":\"Reads\"}],"
                + "\"client\":{\"shop\":[{\"name\":\"reader\",\"description\":\"Reads the shop\"}]}}}";

        assertThat(inFiles(ElementRef.realmRole("reader"), Map.of()))
                .containsEntry(key("description"), scalar("Reads"))
                .doesNotContainKey(key("client"));
        assertThat(inFiles(ElementRef.clientRole("shop", "reader"), Map.of()))
                .containsEntry(key("description"), scalar("Reads the shop"))
                .containsEntry(key("client"), scalar("shop"));
        assertThat(inDocument(document, ElementRef.realmRole("reader")))
                .isEqualTo(inFiles(ElementRef.realmRole("reader"), Map.of()));
        assertThat(inDocument(document, ElementRef.clientRole("shop", "reader")))
                .isEqualTo(inFiles(ElementRef.clientRole("shop", "reader"), Map.of()));
    }

    @Test
    void aSubgroupIsFoundByPath() throws IOException {
        write(
                "40-groups.yaml",
                REALM + "groups:\n  - name: a\n    subGroups:\n      - name: b\n        realmRoles:\n"
                        + "          - reader\n        clientRoles:\n          shop:\n            - admin\n");
        String document = "{\"realm\":\"demo\",\"groups\":[{\"name\":\"a\",\"path\":\"/a\",\"subGroups\":["
                + "{\"name\":\"b\",\"path\":\"/a/b\",\"realmRoles\":[\"reader\"],"
                + "\"clientRoles\":{\"shop\":[\"admin\"]},\"subGroups\":[]}]}]}";

        Map<KeyPath, ComparableValue> files = inFiles(ElementRef.group("/a/b"), Map.of());

        assertThat(files)
                .containsEntry(key("name"), scalar("b"))
                .containsEntry(key("path"), scalar("/a/b"))
                .containsEntry(key("realmRoles"), new ComparableValue.Values(List.of("reader"), false))
                .containsEntry(key("clientRoles.shop"), new ComparableValue.Values(List.of("admin"), false))
                .doesNotContainKey(key("subGroups"));
        assertThat(inDocument(document, ElementRef.group("/a/b"))).isEqualTo(files);
    }

    @Test
    void theRealmViewLeavesElementsOut() throws IOException {
        write(
                "00-realm.yaml",
                REALM + "enabled: true\nattributes:\n  frontendUrl: https://sso\nsmtpServer:\n  host: mail\n"
                        + "identityProviders:\n  - alias: google\n");
        write("20-clients.yaml", REALM + "clients:\n  - clientId: shop\n");
        write("30-roles.yaml", REALM + "roles:\n  realm:\n    - name: reader\n");
        write("40-groups.yaml", REALM + "groups:\n  - name: a\n");
        write(
                "50-links.yaml",
                REALM + "users:\n  - username: jane\ndefaultGroups:\n  - /a\nscopeMappings:\n"
                        + "  - client: shop\n    roles:\n      - reader\n");

        Map<KeyPath, ComparableValue> keys = inFiles(ElementRef.realm("demo"), Map.of());

        assertThat(keys.keySet())
                .containsExactlyInAnyOrder(
                        key("realm"),
                        key("enabled"),
                        key("attributes.frontendUrl"),
                        key("smtpServer.host"),
                        key("identityProviders"));
        assertThat(keys.get(key("identityProviders"))).isInstanceOf(ComparableValue.Block.class);
        String document = "{\"realm\":\"demo\",\"enabled\":true,\"attributes\":{\"frontendUrl\":\"https://sso\"},"
                + "\"smtpServer\":{\"host\":\"mail\"},\"identityProviders\":[{\"alias\":\"google\"}],"
                + "\"clients\":[{\"clientId\":\"shop\"}],\"roles\":{\"realm\":[]},\"groups\":[],\"users\":[],"
                + "\"defaultGroups\":[\"/a\"],\"scopeMappings\":[],\"clientScopeMappings\":{},"
                + "\"defaultRole\":{\"name\":\"default-roles-demo\"}}";
        assertThat(inDocument(document, ElementRef.realm("demo"))).isEqualTo(keys);
    }

    @Test
    void aMissingElementIsEmpty() throws IOException {
        write("20-clients.yaml", REALM + "clients:\n  - clientId: shop\n");
        String document = "{\"realm\":\"demo\",\"clients\":[{\"clientId\":\"shop\"}]}";

        assertThat(this.files.comparableKeys("demo", ElementRef.client("nope"), Map.of()))
                .isEmpty();
        assertThat(this.files.comparableKeys("demo", ElementRef.realmRole("reader"), Map.of()))
                .isEmpty();
        assertThat(this.files.comparableKeys("demo", ElementRef.group("/a"), Map.of()))
                .isEmpty();
        assertThat(this.files.comparableKeys(document, ElementRef.client("nope")))
                .isEmpty();
        assertThat(this.files.comparableKeys(document, ElementRef.clientRole("shop", "admin")))
                .isEmpty();
        assertThat(this.files.comparableKeys(document, ElementRef.realm("demo")))
                .map(ComparableKeys::values)
                .hasValueSatisfying(values -> assertThat(values).containsKey(key("realm")));
    }

    @Test
    void aPlaceholderInABlockIsRenderedWithItsValueOrDefault() throws IOException {
        write(
                "20-clients.yaml",
                REALM + "clients:\n  - clientId: shop\n    protocolMappers:\n"
                        + "      - name: audience\n        protocol: openid-connect\n"
                        + "        config:\n          included.client.audience: \"{{audience}}\"\n"
                        + "          introspection.token.claim: \"{{introspection:true}}\"\n");
        String document = "{\"realm\":\"demo\",\"clients\":[{\"clientId\":\"shop\",\"protocolMappers\":["
                + "{\"name\":\"audience\",\"protocol\":\"openid-connect\",\"config\":{"
                + "\"included.client.audience\":\"shop-api\",\"introspection.token.claim\":\"true\"}}]}]}";

        ComparableValue files = inFiles(ElementRef.client("shop"), Map.of("audience", "shop-api"))
                .get(key("protocolMappers"));

        assertThat(files)
                .isEqualTo(inDocument(document, ElementRef.client("shop")).get(key("protocolMappers")));
    }

    @Test
    void aBlockWithAPlaceholderWithoutValueIsUnresolved() throws IOException {
        write(
                "00-realm.yaml",
                REALM + "identityProviders:\n  - alias: google\n    config:\n      issuer: \"{{issuer}}\"\n");

        assertThat(inFiles(ElementRef.realm("demo"), Map.of()).get(key("identityProviders")))
                .isEqualTo(new ComparableValue.Unresolved("issuer"));
    }

    @Test
    void aSecretOfABlockIsHiddenOnBothSides() throws IOException {
        write(
                "00-realm.yaml",
                REALM + "identityProviders:\n  - alias: google\n    config:\n      clientId: abc\n"
                        + "      clientSecret: \"{{googleClientSecret}}\"\n"
                        + "components:\n  org.keycloak.storage.UserStorageProvider:\n"
                        + "    - name: ldap\n      config:\n        bindCredential:\n"
                        + "          - \"{{ldapBindCredential}}\"\n");
        String placeholders = "{\"realm\":\"demo\",\"identityProviders\":[{\"alias\":\"google\","
                + "\"config\":{\"clientId\":\"abc\",\"clientSecret\":\"{{googleClientSecret}}\"}}],"
                + "\"components\":{\"org.keycloak.storage.UserStorageProvider\":[{\"name\":\"ldap\","
                + "\"config\":{\"bindCredential\":[\"{{ldapBindCredential}}\"]}}]}}";
        String inClear = placeholders
                .replace("{{googleClientSecret}}", "clear-secret")
                .replace("{{ldapBindCredential}}", "clear-credential");
        KeyPath ldap = key("components.\"org.keycloak.storage.UserStorageProvider\"");

        Map<KeyPath, ComparableValue> files = inFiles(ElementRef.realm("demo"), Map.of());
        Map<KeyPath, ComparableValue> keycloak = inDocument(placeholders, ElementRef.realm("demo"));
        Map<KeyPath, ComparableValue> clear = inDocument(inClear, ElementRef.realm("demo"));

        assertThat(files.get(key("identityProviders")))
                .isInstanceOf(ComparableValue.Block.class)
                .isEqualTo(keycloak.get(key("identityProviders")))
                .isEqualTo(clear.get(key("identityProviders")));
        assertThat(files.get(ldap))
                .isInstanceOf(ComparableValue.Block.class)
                .isEqualTo(keycloak.get(ldap))
                .isEqualTo(clear.get(ldap));
        assertThat(clear.toString()).doesNotContain("clear-secret").doesNotContain("clear-credential");
    }

    @Test
    void theListsKeycloakKeepsAsSetsAreUnordered() throws IOException {
        write(
                "00-realm.yaml",
                REALM + "eventsListeners:\n  - jboss-logging\nenabledEventTypes:\n  - LOGIN\n"
                        + "supportedLocales:\n  - en\n");

        Map<KeyPath, ComparableValue> keys = inFiles(ElementRef.realm("demo"), Map.of());

        for (String name : List.of("eventsListeners", "enabledEventTypes", "supportedLocales")) {
            assertThat(keys.get(key(name))).isInstanceOf(ComparableValue.Values.class);
            assertThat(((ComparableValue.Values) keys.get(key(name))).ordered())
                    .as(name)
                    .isFalse();
        }
    }

    private ElementDiff diffOf(final ElementRef ref, final String document) {
        ComparableKeys keycloak = this.files.comparableKeys(document, ref).orElseThrow();
        return ElementDiff.compare(
                this.files.comparableKeys("demo", ref, Map.of()).orElseThrow(), keycloak, keycloak);
    }

    @Test
    void aHandWrittenProtocolMapperIsKeycloaksWithItsDefaults() throws IOException {
        write(
                "20-clients.yaml",
                REALM + "clients:\n  - clientId: shop\n    protocolMappers:\n      - name: audience\n"
                        + "        protocolMapper: oidc-audience-mapper\n        config:\n"
                        + "          included.client.audience: shop\n");
        String same = "{\"realm\":\"demo\",\"clients\":[{\"clientId\":\"shop\",\"protocolMappers\":["
                + "{\"name\":\"audience\",\"protocol\":\"openid-connect\",\"protocolMapper\":\"oidc-audience-mapper\","
                + "\"consentRequired\":false,\"config\":{\"included.client.audience\":\"shop\","
                + "\"access.token.claim\":\"true\"}}]}]}";
        String changed = same.replace("\"included.client.audience\":\"shop\"", "\"included.client.audience\":\"x\"");
        String added = same.replace(
                "]}]}", ",{\"name\":\"groups\",\"protocol\":\"openid-connect\",\"protocolMapper\":\"g\"}]}]}");

        assertThat(diffOf(ElementRef.client("shop"), same).noDifference()).isTrue();
        assertThat(diffOf(ElementRef.client("shop"), changed).different())
                .extracting(ElementDiff.Difference::key)
                .containsExactly(key("protocolMappers"));
        assertThat(diffOf(ElementRef.client("shop"), added).different()).hasSize(1);
    }

    @Test
    void anIdentityProviderWithoutTheDefaultsOfKeycloakIsKeycloaks() throws IOException {
        write(
                "00-realm.yaml",
                REALM + "identityProviders:\n  - alias: google\n    providerId: google\n    config:\n"
                        + "      clientId: shop\n");
        String same = "{\"realm\":\"demo\",\"identityProviders\":[{\"alias\":\"google\",\"providerId\":\"google\","
                + "\"enabled\":true,\"trustEmail\":false,\"firstBrokerLoginFlowAlias\":\"first broker login\","
                + "\"config\":{\"clientId\":\"shop\",\"syncMode\":\"LEGACY\"}}]}";

        assertThat(diffOf(ElementRef.realm("demo"), same).noDifference()).isTrue();
        assertThat(diffOf(ElementRef.realm("demo"), same.replace("\"providerId\":\"google\"", "\"providerId\":\"x\""))
                        .different())
                .hasSize(1);
    }

    @Test
    void anObjectWithoutProtocolIsAnOpenIdConnectOne() throws IOException {
        write("00-realm.yaml", REALM + "clientScopes:\n  - name: shop-scope\n");
        String document = "{\"realm\":\"demo\",\"clientScopes\":["
                + "{\"name\":\"profile\",\"protocol\":\"openid-connect\",\"attributes\":{\"a\":\"b\"}},"
                + "{\"name\":\"shop-scope\",\"protocol\":\"openid-connect\"}]}";
        ComparableKeys normalized = new ComparableKeys(Map.of(
                key("clientScopes"),
                inDocument(
                                "{\"realm\":\"demo\",\"clientScopes\":[{\"name\":\"shop-scope\","
                                        + "\"protocol\":\"openid-connect\"}]}",
                                ElementRef.realm("demo"))
                        .get(key("clientScopes"))));

        ElementDiff diff = ElementDiff.compare(
                this.files
                        .comparableKeys("demo", ElementRef.realm("demo"), Map.of())
                        .orElseThrow(),
                this.files.comparableKeys(document, ElementRef.realm("demo")).orElseThrow(),
                normalized);

        assertThat(diff.different()).isEmpty();
    }

    @Test
    void aListWithTwoObjectsOfTheSameNameIsComparedAsAWhole() {
        String document = "{\"realm\":\"demo\",\"clientScopes\":[{\"name\":\"a\",\"x\":\"1\"},{\"name\":\"a\"}]}";

        ComparableValue.Block scopes = (ComparableValue.Block)
                inDocument(document, ElementRef.realm("demo")).get(key("clientScopes"));

        assertThat(scopes.items()).isEmpty();
    }

    @Test
    void aStepAddedToAFlowIsADifference() throws IOException {
        write(
                "00-realm.yaml",
                REALM + "authenticationFlows:\n  - alias: custom\n    authenticationExecutions:\n"
                        + "      - authenticator: auth-cookie\n        requirement: ALTERNATIVE\n");
        String one = "{\"realm\":\"demo\",\"authenticationFlows\":[{\"alias\":\"custom\",\"builtIn\":false,"
                + "\"authenticationExecutions\":[{\"authenticator\":\"auth-cookie\",\"requirement\":\"ALTERNATIVE\","
                + "\"priority\":10,\"userSetupAllowed\":false}]}]}";
        String two = one.replace(
                "\"userSetupAllowed\":false}]",
                "\"userSetupAllowed\":false},{\"authenticator\":\"auth-spnego\",\"requirement\":\"DISABLED\"}]");

        assertThat(diffOf(ElementRef.realm("demo"), one).noDifference()).isTrue();
        assertThat(diffOf(ElementRef.realm("demo"), two).different()).hasSize(1);
    }

    @Test
    void theDerivedKeysOfARoleAreNotCompared() throws IOException {
        write(
                "30-roles.yaml",
                REALM + "roles:\n  realm:\n    - name: manager\n    - name: boss\n      composites:\n"
                        + "        realm:\n          - manager\n");
        String document = "{\"realm\":\"demo\",\"roles\":{\"realm\":["
                + "{\"name\":\"manager\",\"clientRole\":false,\"composite\":false},"
                + "{\"name\":\"boss\",\"clientRole\":false,\"composite\":true,"
                + "\"composites\":{\"realm\":[\"manager\"]}}]}}";

        assertThat(diffOf(ElementRef.realmRole("manager"), document).noDifference())
                .isTrue();
        assertThat(diffOf(ElementRef.realmRole("boss"), document).noDifference())
                .isTrue();
    }
}
