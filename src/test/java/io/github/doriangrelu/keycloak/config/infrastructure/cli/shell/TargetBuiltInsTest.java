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

package io.github.doriangrelu.keycloak.config.infrastructure.cli.shell;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.doriangrelu.keycloak.config.application.definition.AssignableRole;
import io.github.doriangrelu.keycloak.config.application.definition.ClientSecrets;
import io.github.doriangrelu.keycloak.config.application.definition.Connection;
import io.github.doriangrelu.keycloak.config.application.definition.ExtractedRealm;
import io.github.doriangrelu.keycloak.config.application.definition.KeycloakUnreachableException;
import io.github.doriangrelu.keycloak.config.application.definition.RealmNotFoundOnTargetException;
import io.github.doriangrelu.keycloak.config.application.definition.RealmSnapshot;
import io.github.doriangrelu.keycloak.config.application.definition.RoleCatalog;
import io.github.doriangrelu.keycloak.config.application.importation.ImportFile;
import io.github.doriangrelu.keycloak.config.application.importation.ImportReport;
import io.github.doriangrelu.keycloak.config.domain.definition.GrantType;
import io.github.doriangrelu.keycloak.config.domain.definition.RealmDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.Target;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.BuiltIns;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.DefinedRolesRule;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.ElementKeys;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyValue;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Outcome;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.RealmContext;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/** Where the shell takes the roles and clients Keycloak creates: the target when it can, the reference otherwise. */
class TargetBuiltInsTest {

    private static final BuiltIns REFERENCE =
            new BuiltIns(Set.of("account"), Set.of("offline_access", "default-roles-realm_name_placeholder"), Map.of());
    private static final BuiltIns ON_TARGET = new BuiltIns(
            Set.of("account", "realm-management"),
            Set.of("offline_access", "default-roles-demo"),
            Map.of("realm-management", Set.of("view-users")));
    private static final String WARNING = "Keycloak built-in roles and clients read from the reference realm: ";

    private final ShellSession session = new ShellSession();
    private final Map<String, String> environment = new HashMap<>();
    private final List<String> warnings = new ArrayList<>();
    private RealmDefinition realm = realmNamed("demo");
    /** How many times the realm files were read. */
    private int realmReads;

    private final TargetBuiltIns builtIns = new TargetBuiltIns(
            () -> REFERENCE,
            this.session,
            folder -> {
                this.realmReads++;
                return Optional.of(this.realm).filter(found -> found.folder().equals(folder));
            },
            name -> Optional.ofNullable(this.environment.get(name)));

    private static RealmDefinition realmNamed(final String name) {
        return new RealmDefinition(
                "demo", Optional.of(TemplatedValue.of(name)), List.of(), List.of(), List.of(), Set.of(), List.of());
    }

    private BuiltIns read() {
        return this.builtIns.builtIns(this.warnings::add);
    }

    /**
     * A templated realm name renders differently on each environment: the default roles of the realm rendered here are
     * left out, as offline, so that they are neither offered nor written in the files.
     */
    @Test
    void aTemplatedRealmNameLeavesOutItsDefaultRoles() {
        this.realm = realmNamed("{{env}}-Demo");
        this.environment.put("KCC_VAR_env", "dev");
        FakeConnection connection = new FakeConnection(
                "local",
                () -> new BuiltIns(
                        Set.of("account"),
                        Set.of("offline_access", "default-roles-dev-demo"),
                        Map.of("account", Set.of("view-profile"))));
        this.session.connect(connection);
        this.session.open("demo");

        BuiltIns read = read();

        assertThat(read.realmRoles()).containsExactly("offline_access");
        assertThat(read.clientRoles()).containsEntry("account", Set.of("view-profile"));
        assertThat(RoleCatalog.of(this.realm, read).stream().map(AssignableRole::label))
                .containsExactly("offline_access", "account/view-profile");
        ElementKeys group = new ElementKeys(Map.of(
                KeyPath.parse("realmRoles"),
                new KeyValue.Listed(List.of(TemplatedValue.of("default-roles-dev-demo")))));
        assertThat(new DefinedRolesRule().check(group, new RealmContext(this.realm, Optional.empty(), read)))
                .isEqualTo(
                        new DefinedRolesRule().check(group, new RealmContext(this.realm, Optional.empty(), REFERENCE)))
                .isEqualTo(Outcome.UNVERIFIABLE);
    }

    @Test
    void aLiteralRealmNameKeepsItsDefaultRoles() {
        FakeConnection connection = new FakeConnection("local", () -> ON_TARGET);
        this.session.connect(connection);
        this.session.open("demo");

        assertThat(read().realmRoles()).contains("default-roles-demo");
    }

    @Test
    void theRealmFilesAreReadOnceForTheKeptElements() {
        this.realm = realmNamed("{{env}}-demo");
        this.environment.put("KCC_VAR_env", "dev");
        FakeConnection connection = new FakeConnection("local", () -> ON_TARGET);
        this.session.connect(connection);
        this.session.open("demo");

        read();
        read();
        this.builtIns.builtIns();
        this.session.variables().remember("env", "test");
        read();

        assertThat(this.realmReads).isEqualTo(1);
        assertThat(connection.reads).containsExactly("dev-demo", "test-demo");
    }

    @Test
    void offlineUsesTheReference() {
        this.session.open("demo");

        assertThat(read()).isEqualTo(REFERENCE);
        assertThat(this.warnings).isEmpty();
    }

    @Test
    void connectedWithoutRealmUsesTheReference() {
        FakeConnection connection = new FakeConnection("local", () -> ON_TARGET);
        this.session.connect(connection);

        assertThat(read()).isEqualTo(REFERENCE);
        assertThat(connection.reads).isEmpty();
    }

    @Test
    void connectedUsesTheTarget() {
        FakeConnection connection = new FakeConnection("local", () -> ON_TARGET);
        this.session.connect(connection);
        this.session.open("demo");

        assertThat(read()).isEqualTo(ON_TARGET);
        assertThat(connection.reads).containsExactly("demo");
        assertThat(this.warnings).isEmpty();
    }

    @Test
    void theRealmNameIsRenderedWithTheKnownValues() {
        this.realm = realmNamed("{{env}}-demo");
        this.environment.put("KCC_VAR_env", "dev");
        FakeConnection connection = new FakeConnection("local", () -> ON_TARGET);
        this.session.connect(connection);
        this.session.open("demo");

        read();
        this.session.variables().remember("env", "test");
        read();

        assertThat(connection.reads).containsExactly("dev-demo", "test-demo");
    }

    @Test
    void theTargetIsReadOnceThenCached() {
        FakeConnection connection = new FakeConnection("local", () -> ON_TARGET);
        this.session.connect(connection);
        this.session.open("demo");

        read();
        read();
        this.builtIns.builtIns();

        assertThat(connection.reads).hasSize(1);
    }

    @Test
    void connectForgetsTheCache() {
        FakeConnection first = new FakeConnection("local", () -> ON_TARGET);
        this.session.connect(first);
        this.session.open("demo");
        read();
        FakeConnection second = new FakeConnection("local", () -> ON_TARGET);

        this.session.connect(second);
        read();

        assertThat(first.reads).hasSize(1);
        assertThat(second.reads).hasSize(1);
    }

    @Test
    void disconnectForgetsTheCache() {
        FakeConnection connection = new FakeConnection("local", () -> ON_TARGET);
        this.session.connect(connection);
        this.session.open("demo");
        read();

        this.session.disconnect();

        assertThat(read()).isEqualTo(REFERENCE);
        this.session.connect(connection);
        read();
        assertThat(connection.reads).hasSize(2);
    }

    @Test
    void realmOpenForgetsTheCache() {
        FakeConnection connection = new FakeConnection("local", () -> ON_TARGET);
        this.session.connect(connection);
        this.session.open("demo");
        read();

        this.session.open("demo");
        read();

        assertThat(connection.reads).hasSize(2);
    }

    @Test
    void anAppliedImportForgetsTheCache() {
        FakeConnection connection = new FakeConnection("local", () -> ON_TARGET);
        this.session.connect(connection);
        this.session.open("demo");
        read();

        this.session.forgetBuiltIns();
        read();

        assertThat(connection.reads).hasSize(2);
    }

    @Test
    void aFailureFallsBackWithOneWarning() {
        FakeConnection connection = new FakeConnection("local", () -> {
            throw new KeycloakUnreachableException(target("local"), "secret-value-123 timed out", null);
        });
        this.session.connect(connection);
        this.session.open("demo");

        assertThat(read()).isEqualTo(REFERENCE);
        assertThat(read()).isEqualTo(REFERENCE);

        assertThat(this.warnings).containsExactly(WARNING + "Keycloak unreachable");
        assertThat(connection.reads).hasSize(1);
    }

    @Test
    void aFailureWithoutOutputKeepsTheWarningForTheNextOne() {
        FakeConnection connection = new FakeConnection("local", () -> {
            throw new IllegalStateException("boom");
        });
        this.session.connect(connection);
        this.session.open("demo");

        assertThat(this.builtIns.builtIns()).isEqualTo(REFERENCE);
        read();
        read();

        assertThat(this.warnings).containsExactly(WARNING + "the reading failed");
    }

    @Test
    void anUnresolvedRealmNameFallsBackWithoutItsValue() {
        this.realm = realmNamed("{{env}}-demo");
        FakeConnection connection = new FakeConnection("local", () -> ON_TARGET);
        this.session.connect(connection);
        this.session.open("demo");

        assertThat(read()).isEqualTo(REFERENCE);

        assertThat(this.warnings).containsExactly(WARNING + "variable 'env' has no value");
        assertThat(connection.reads).isEmpty();
    }

    @Test
    void aRealmMissingOnTheTargetUsesTheReferenceSilently() {
        FakeConnection connection = new FakeConnection("local", () -> {
            throw new RealmNotFoundOnTargetException("demo", target("local"));
        });
        this.session.connect(connection);
        this.session.open("demo");

        assertThat(read()).isEqualTo(REFERENCE);
        assertThat(this.warnings).isEmpty();
    }

    private static Target target(final String name) {
        return new Target(
                name,
                "https://" + name + ".example.org",
                "master",
                "cli",
                GrantType.CLIENT_CREDENTIALS,
                Optional.empty(),
                true,
                Duration.ofSeconds(5));
    }

    /** Answers the built-ins of the test and records the realms read. */
    private static final class FakeConnection implements Connection {

        private final Target target;
        private final Supplier<BuiltIns> answer;
        final List<String> reads = new ArrayList<>();

        FakeConnection(final String name, final Supplier<BuiltIns> answer) {
            this.target = TargetBuiltInsTest.target(name);
            this.answer = answer;
        }

        @Override
        public Target target() {
            return this.target;
        }

        @Override
        public String keycloakVersion() {
            return "26.5.3";
        }

        @Override
        public ImportReport dryRun(final List<ImportFile> files) {
            throw new AssertionError("no dry run");
        }

        @Override
        public ImportReport apply(final List<ImportFile> files) {
            throw new AssertionError("no import");
        }

        @Override
        public ExtractedRealm extract(final String realm, final boolean withUsers) {
            throw new AssertionError("no extraction");
        }

        @Override
        public RealmSnapshot snapshot(final String realm) {
            throw new AssertionError("no snapshot");
        }

        @Override
        public ClientSecrets clientSecrets(final String realm) {
            throw new AssertionError("no secret");
        }

        @Override
        public BuiltIns builtIns(final String realm) {
            this.reads.add(realm);
            return this.answer.get();
        }

        @Override
        public void close() {}
    }
}
