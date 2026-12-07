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

package io.github.doriangrelu.keycloak.config.application.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.doriangrelu.keycloak.config.application.common.ApplicationException;
import io.github.doriangrelu.keycloak.config.application.definition.port.Questions;
import io.github.doriangrelu.keycloak.config.application.importation.ImportFile;
import io.github.doriangrelu.keycloak.config.application.importation.ImportReport;
import io.github.doriangrelu.keycloak.config.domain.definition.GrantType;
import io.github.doriangrelu.keycloak.config.domain.definition.RealmDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.Target;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ComparableKeys;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ComparableValue;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ElementDiff;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ElementRef;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DiffElementTest {

    private static final Target DEV = new Target(
            "dev",
            "https://dev.example.org",
            "master",
            "cli",
            GrantType.CLIENT_CREDENTIALS,
            Optional.empty(),
            true,
            Duration.ofSeconds(5));
    private static final String RAW = "raw document";
    private static final String NORMALIZED = "normalized document";

    private final Map<String, String> environment = new HashMap<>();
    private final VariableValues remembered = new VariableValues();
    /** The realms the double was asked a snapshot of. */
    private final List<String> snapshots = new ArrayList<>();

    private FakeRealmDefinitions definitions = definitionsOf("demo");

    private final Connection connection = new Connection() {
        @Override
        public Target target() {
            return DEV;
        }

        @Override
        public String keycloakVersion() {
            return "26.5.3";
        }

        @Override
        public ImportReport dryRun(final List<ImportFile> files) {
            throw new AssertionError("a diff simulates nothing");
        }

        @Override
        public ImportReport apply(final List<ImportFile> files) {
            throw new AssertionError("a diff writes nothing");
        }

        @Override
        public ExtractedRealm extract(final String realm, final boolean withUsers) {
            throw new AssertionError("a diff takes a snapshot");
        }

        @Override
        public RealmSnapshot snapshot(final String realm) {
            snapshots.add(realm);
            return new RealmSnapshot(NORMALIZED, RAW);
        }

        @Override
        public ClientSecrets clientSecrets(final String realm) {
            throw new AssertionError("a diff reads no secret");
        }

        @Override
        public io.github.doriangrelu.keycloak.config.domain.definition.rules.BuiltIns builtIns(final String realm) {
            throw new UnsupportedOperationException("no built-ins in this test");
        }

        @Override
        public void close() {}
    };

    private static FakeRealmDefinitions definitionsOf(final String realm) {
        return new FakeRealmDefinitions(new RealmDefinition(
                "demo", Optional.of(TemplatedValue.of(realm)), List.of(), List.of(), List.of(), Set.of(), List.of()));
    }

    /** A Questions that fails when called: a diff asks nothing. */
    private static Questions noQuestion() {
        return (Questions) Proxy.newProxyInstance(
                DiffElementTest.class.getClassLoader(), new Class<?>[] {Questions.class}, (proxy, method, args) -> {
                    throw new AssertionError("no question expected: " + method.getName());
                });
    }

    private DiffElement diffElement() {
        ResolveVariables resolver = new ResolveVariables(
                new ListVariables(this.definitions),
                name -> Optional.ofNullable(this.environment.get(name)),
                noQuestion());
        return new DiffElement(resolver, this.definitions);
    }

    private static ComparableKeys keys(final String key, final String value) {
        return new ComparableKeys(Map.of(KeyPath.parse(key), new ComparableValue.Scalar(value)));
    }

    private void inFiles(final ElementRef ref, final ComparableKeys keys) {
        this.definitions.comparableInFiles.put(ref, keys);
    }

    private void inKeycloak(final ElementRef ref, final ComparableKeys raw, final ComparableKeys normalized) {
        this.definitions
                .comparableInDocuments
                .computeIfAbsent(RAW, document -> new HashMap<>())
                .put(ref, raw);
        this.definitions
                .comparableInDocuments
                .computeIfAbsent(NORMALIZED, document -> new HashMap<>())
                .put(ref, normalized);
    }

    @Test
    void theRealmIsReadOnceFromTheTarget() {
        ElementRef shop = ElementRef.client("shop");
        inFiles(shop, keys("rootUrl", "https://shop.example.org"));
        inKeycloak(shop, keys("rootUrl", "https://shop.example.org"), keys("rootUrl", "https://shop.example.org"));

        ElementDiff diff = diffElement().diff("demo", shop, this.connection, Map.of(), this.remembered);

        assertThat(diff.noDifference()).isTrue();
        assertThat(this.snapshots).containsExactly("demo");
    }

    @Test
    void aTemplatedClientIdIsRenderedToFindIt() {
        this.definitions = definitionsOf("{{env}}-realm");
        this.definitions.sources = Map.of("00-realm.yaml", "realm: {{env}}-realm\nclientId: {{env}}-shop");
        ElementRef written = ElementRef.client("{{env}}-shop");
        inFiles(written, keys("rootUrl", "https://files.example.org"));
        ElementRef rendered = ElementRef.client("dev-shop");
        inKeycloak(rendered, keys("rootUrl", "https://keycloak.example.org"), keys("rootUrl", "https://k"));

        ElementDiff diff = diffElement().diff("demo", written, this.connection, Map.of("env", "dev"), this.remembered);

        assertThat(this.snapshots).containsExactly("dev-realm");
        assertThat(this.definitions.comparedWith).containsExactly(Map.entry("env", "dev"));
        assertThat(diff.different())
                .containsExactly(new ElementDiff.Difference(
                        KeyPath.parse("rootUrl"),
                        new ComparableValue.Scalar("https://files.example.org"),
                        new ComparableValue.Scalar("https://keycloak.example.org")));
    }

    @Test
    void theRenderedClientIdIsFoundToo() {
        this.definitions = definitionsOf("demo");
        this.definitions.sources = Map.of("20-clients.yaml", "clientId: {{env:dev}}-shop");
        ElementRef rendered = ElementRef.client("dev-shop");
        inFiles(rendered, keys("rootUrl", "https://shop.example.org"));
        inKeycloak(rendered, keys("rootUrl", "https://shop.example.org"), keys("rootUrl", "https://shop.example.org"));

        ElementDiff diff = diffElement().diff("demo", rendered, this.connection, Map.of(), this.remembered);

        assertThat(diff.noDifference()).isTrue();
    }

    @Test
    void anElementMissingFromTheFilesFailsWithCode2() {
        assertThatThrownBy(() -> diffElement()
                        .diff("demo", ElementRef.client("absent"), this.connection, Map.of(), this.remembered))
                .isInstanceOf(ApplicationException.class)
                .isNotInstanceOf(RealmNotFoundOnTargetException.class)
                .hasMessage("Client 'absent' is not in the files of 'demo'");
        assertThatThrownBy(() -> diffElement()
                        .diff(
                                "demo",
                                ElementRef.clientRole("shop", "viewer"),
                                this.connection,
                                Map.of(),
                                this.remembered))
                .hasMessage("Role 'viewer' of client 'shop' is not in the files of 'demo'");
    }

    @Test
    void anElementMissingFromKeycloakFailsWithCode2() {
        ElementRef group = ElementRef.group("/staff/admins");
        inFiles(group, keys("name", "admins"));

        assertThatThrownBy(() -> diffElement().diff("demo", group, this.connection, Map.of(), this.remembered))
                .isInstanceOf(ApplicationException.class)
                .isNotInstanceOf(RealmNotFoundOnTargetException.class)
                .hasMessage(
                        "Group '/staff/admins' is not on dev: it is only in the files; 'realm dry-run' shows what an import would create");
    }

    @Test
    void anElementLeftOutOfTheNormalizedDocumentHasNothingOnlyInKeycloak() {
        ElementRef role = ElementRef.realmRole("offline_access");
        inFiles(role, keys("name", "offline_access"));
        this.definitions
                .comparableInDocuments
                .computeIfAbsent(RAW, document -> new HashMap<>())
                .put(role, keys("name", "offline_access"));

        ElementDiff diff = diffElement().diff("demo", role, this.connection, Map.of(), this.remembered);

        assertThat(diff.noDifference()).isTrue();
    }

    @Test
    void theValuesComeFromTheOptionThenTheSessionThenTheEnvironment() {
        this.definitions.sources = Map.of("00-realm.yaml", "a: {{first}}\nb: {{second}}\nc: {{third}}\nd: {{fourth}}");
        this.remembered.remember("first", "remembered");
        this.remembered.remember("second", "remembered");
        this.environment.put("KCC_VAR_first", "environment");
        this.environment.put("KCC_VAR_third", "environment");
        ElementRef shop = ElementRef.client("shop");
        inFiles(shop, keys("rootUrl", "https://shop.example.org"));
        inKeycloak(shop, keys("rootUrl", "https://shop.example.org"), keys("rootUrl", "https://shop.example.org"));

        diffElement().diff("demo", shop, this.connection, Map.of("first", "given"), this.remembered);

        assertThat(this.definitions.comparedWith)
                .containsOnly(
                        Map.entry("first", "given"),
                        Map.entry("second", "remembered"),
                        Map.entry("third", "environment"));
    }

    @Test
    void noValueIsRemembered() {
        this.definitions.sources = Map.of("00-realm.yaml", "url: {{shopUrl}}");
        ElementRef shop = ElementRef.client("shop");
        inFiles(shop, keys("rootUrl", "https://shop.example.org"));
        inKeycloak(shop, keys("rootUrl", "https://shop.example.org"), keys("rootUrl", "https://shop.example.org"));

        diffElement().diff("demo", shop, this.connection, Map.of("shopUrl", "https://given"), this.remembered);

        assertThat(this.remembered.get("shopUrl")).isEmpty();
    }

    @Test
    void theRealmNameIsRenderedForTheHeader() {
        this.definitions = definitionsOf("{{env:dev}}-realm");
        this.definitions.sources = Map.of("00-realm.yaml", "realm: {{env:dev}}-realm");

        assertThat(diffElement().realmName("demo", Map.of(), this.remembered)).isEqualTo("dev-realm");
        assertThat(diffElement().realmName("demo", Map.of("env", "prod"), this.remembered))
                .isEqualTo("prod-realm");
    }

    @Test
    void aRealmNameWithoutValueFailsWithCode2() {
        this.definitions = definitionsOf("{{env}}-realm");
        this.definitions.sources = Map.of("00-realm.yaml", "realm: {{env}}-realm");

        assertThatThrownBy(() ->
                        diffElement().diff("demo", ElementRef.realm("x"), this.connection, Map.of(), this.remembered))
                .isInstanceOf(MissingVariableException.class);
        assertThat(this.snapshots).isEmpty();
    }
}
