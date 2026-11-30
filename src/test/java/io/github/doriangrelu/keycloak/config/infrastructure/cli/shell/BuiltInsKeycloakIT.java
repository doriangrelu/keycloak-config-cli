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

import io.github.doriangrelu.keycloak.config.AbstractImportIT;
import io.github.doriangrelu.keycloak.config.application.definition.ReadRealms;
import io.github.doriangrelu.keycloak.config.application.definition.RuleBook;
import io.github.doriangrelu.keycloak.config.application.definition.port.KeycloakBuiltIns;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.BuiltIns;
import io.github.doriangrelu.keycloak.config.infrastructure.cli.CommandLineConfiguration;
import io.github.doriangrelu.keycloak.config.infrastructure.cli.ShellAdaptersConfiguration;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.KeycloakBuilder;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.representations.idm.GroupRepresentation;
import org.keycloak.representations.idm.RealmRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.shell.core.ShellRunner;
import org.springframework.shell.core.autoconfigure.SpringShellAutoConfiguration;
import org.springframework.shell.core.command.CommandParser;
import org.springframework.shell.core.command.CommandRegistry;
import org.testcontainers.containers.GenericContainer;

/**
 * Connected to a real Keycloak, the roles and clients Keycloak created in the opened realm come from the target, even
 * without a reference realm for its version (the reference is empty here): a group is given a role of
 * {@code realm-management} and the default roles of the realm, then imported; a role created by hand in the console is
 * never taken for one of Keycloak's own.
 */
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class BuiltInsKeycloakIT {

    private static final GenericContainer<?> KEYCLOAK = AbstractImportIT.KEYCLOAK_CONTAINER;
    private static final String URL = System.getProperty("keycloak.url");
    private static final String ADMIN = KEYCLOAK.getEnvMap().get("KEYCLOAK_ADMIN");
    private static final String ADMIN_PASSWORD = KEYCLOAK.getEnvMap().get("KEYCLOAK_ADMIN_PASSWORD");

    private static final String REALM = "shell-built-ins-it";
    private static final String REFERENCE_WARNING = "read from the reference realm";

    @TempDir
    Path root;

    /** The realm exists on the target, with a realm role created by hand in the console. */
    @BeforeAll
    static void createTheRealm() {
        removeTheRealm();
        try (Keycloak admin = admin()) {
            RealmRepresentation realm = new RealmRepresentation();
            realm.setRealm(REALM);
            realm.setEnabled(true);
            admin.realms().create(realm);
            RoleRepresentation manager = new RoleRepresentation();
            manager.setName("manager");
            admin.realm(REALM).roles().create(manager);
        }
    }

    /** The realm lives in the container shared by the other ITs: it is removed. */
    @AfterAll
    static void removeTheRealm() {
        try (Keycloak admin = admin()) {
            admin.realms().findAll().stream()
                    .filter(realm -> REALM.equals(realm.getRealm()))
                    .forEach(realm -> admin.realm(realm.getRealm()).remove());
        }
    }

    private ApplicationContextRunner shellContexts() throws Exception {
        Files.writeString(
                this.root.resolve("kcc-targets.yaml"),
                "targets:\n  local:\n    url: " + URL + "\n    user: " + ADMIN + "\n",
                StandardCharsets.UTF_8);
        Path folder = Files.createDirectories(this.root.resolve(REALM));
        Files.writeString(
                folder.resolve("00-realm.yaml"), "realm: " + REALM + "\nenabled: true\n", StandardCharsets.UTF_8);
        Map<String, String> environment = Map.of("KCC_LOCAL_PASSWORD", ADMIN_PASSWORD);
        return new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withConfiguration(AutoConfigurations.of(SpringShellAutoConfiguration.class))
                .withUserConfiguration(
                        CommandLineConfiguration.class,
                        ShellCommandConfiguration.class,
                        ShellAdaptersConfiguration.class)
                .withBean(EnvironmentVariables.class, () -> environment::get)
                // as for a version of Keycloak without reference realm: only the target knows its own elements
                .withBean("referenceBuiltIns", KeycloakBuiltIns.class, () -> BuiltIns::none)
                .withPropertyValues(
                        "run.operation=SHELL",
                        "shell.root=" + this.root.toString().replace('\\', '/'));
    }

    /** What a launch gave: the exit code and what it printed. */
    private record Outcome(int exitCode, String output) {}

    private Outcome script(final ApplicationContext context, final String... lines) throws Exception {
        Path file = this.root.resolve("session.kcc");
        Files.writeString(file, String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
        StringWriter output = new StringWriter();
        ShellLauncher launcher = new ShellLauncher(
                new ShellProperties(this.root, null, null, REALM, file, null),
                context.getBean(RuleBook.class),
                context.getBean(ReadRealms.class),
                context.getBean(ShellSession.class),
                context.getBean(CommandParser.class),
                context.getBean(CommandRegistry.class),
                context.getBeanProvider(ShellRunner.class),
                new PrintWriter(output, true),
                context.getBean(ConnectionCommands.class));
        launcher.run(new DefaultApplicationArguments());
        return new Outcome(launcher.getExitCode(), output.toString());
    }

    @Test
    void aGroupGetsARealmManagementRoleFromTheTarget() throws Exception {
        shellContexts().run(context -> {
            Outcome outcome = script(
                    context,
                    "connect local",
                    "group create --name auditors --realm-roles offline_access,default-roles-" + REALM
                            + " --client-roles realm-management/view-users --declare-type",
                    "realm import --apply");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output())
                    .contains("Group '/auditors' written")
                    .contains("Realm '" + REALM + "' imported on local")
                    .doesNotContain(REFERENCE_WARNING)
                    .doesNotContain("group.defined-roles");
            assertThat(Files.readString(this.root.resolve(REALM + "/40-groups.yaml"), StandardCharsets.UTF_8))
                    .contains("view-users")
                    .contains("default-roles-" + REALM);
        });
        try (Keycloak admin = admin()) {
            RealmResource realm = admin.realm(REALM);
            GroupRepresentation auditors = realm.groups().groups().stream()
                    .filter(group -> group.getName().equals("auditors"))
                    .findFirst()
                    .orElseThrow();
            String realmManagement = realm.clients()
                    .findByClientId("realm-management")
                    .getFirst()
                    .getId();
            List<String> clientRoles =
                    realm.groups().group(auditors.getId()).roles().clientLevel(realmManagement).listAll().stream()
                            .map(RoleRepresentation::getName)
                            .toList();
            List<String> realmRoles = realm.groups().group(auditors.getId()).roles().realmLevel().listAll().stream()
                    .map(RoleRepresentation::getName)
                    .toList();
            assertThat(clientRoles).containsExactly("view-users");
            assertThat(realmRoles).contains("offline_access", "default-roles-" + REALM);
        }
    }

    @Test
    void aHandMadeRoleIsRefusedByTheRule() throws Exception {
        shellContexts().run(context -> {
            Files.writeString(
                    this.root.resolve(REALM + "/40-groups.yaml"),
                    "realm: " + REALM + "\ngroups:\n  - name: managers\n    realmRoles:\n      - manager\n",
                    StandardCharsets.UTF_8);

            Outcome outcome = script(
                    context,
                    "connect local",
                    "realm open " + REALM,
                    "group create --name others --realm-roles manager --client-roles none");

            assertThat(outcome.exitCode()).isEqualTo(2);
            assertThat(outcome.output())
                    .contains("[required] group.defined-roles")
                    .contains("Role 'manager' is neither defined in the realm files nor created by Keycloak")
                    .doesNotContain(REFERENCE_WARNING);
        });
    }

    private static Keycloak admin() {
        return KeycloakBuilder.builder()
                .serverUrl(URL)
                .realm("master")
                .clientId("admin-cli")
                .username(ADMIN)
                .password(ADMIN_PASSWORD)
                .build();
    }
}
