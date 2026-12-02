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
import io.github.doriangrelu.keycloak.config.infrastructure.cli.CommandLineConfiguration;
import io.github.doriangrelu.keycloak.config.infrastructure.cli.ShellAdaptersConfiguration;
import jakarta.ws.rs.core.Response;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.KeycloakBuilder;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.ClientScopeRepresentation;
import org.keycloak.representations.idm.RealmRepresentation;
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
 * The built-in hardening rules for the realm against a real Keycloak: a realm created by the shell with the defaults of
 * the rules imports without change, and Keycloak keeps the values.
 */
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class RealmRulesKeycloakIT {

    private static final GenericContainer<?> KEYCLOAK = AbstractImportIT.KEYCLOAK_CONTAINER;
    private static final String URL = System.getProperty("keycloak.url");
    private static final String ADMIN = KEYCLOAK.getEnvMap().get("KEYCLOAK_ADMIN");
    private static final String ADMIN_PASSWORD = KEYCLOAK.getEnvMap().get("KEYCLOAK_ADMIN_PASSWORD");

    private static final String REALM = "shell-realm-rules-it";

    @TempDir
    Path root;

    @BeforeAll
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
        return new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withConfiguration(AutoConfigurations.of(SpringShellAutoConfiguration.class))
                .withUserConfiguration(
                        CommandLineConfiguration.class,
                        ShellCommandConfiguration.class,
                        ShellAdaptersConfiguration.class)
                .withBean(EnvironmentVariables.class, () -> Map.of("KCC_LOCAL_PASSWORD", ADMIN_PASSWORD)::get)
                .withPropertyValues(
                        "run.operation=SHELL",
                        "shell.root=" + this.root.toString().replace('\\', '/'));
    }

    private record Outcome(int exitCode, String output) {}

    private Outcome script(final ApplicationContext context, final String... lines) throws Exception {
        Path file = this.root.resolve("session.kcc");
        Files.writeString(file, String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
        StringWriter output = new StringWriter();
        ShellLauncher launcher = new ShellLauncher(
                new ShellProperties(this.root, null, null, null, file, null),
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
    void aCreatedRealmImportsWithoutChange() throws Exception {
        shellContexts().run(context -> {
            Outcome outcome = script(
                    context,
                    "realm create --folder " + REALM + " --realm " + REALM + " --format yaml",
                    "realm open " + REALM,
                    "client create --id spa --type spa --url https://spa.example.org --declare-type",
                    "connect local",
                    "realm import --apply",
                    "realm dry-run");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output())
                    .contains("Realm '" + REALM + "' imported on local: ")
                    .contains("Dry run: no change pending.");
        });
        try (Keycloak admin = admin()) {
            RealmRepresentation realm = admin.realm(REALM).toRepresentation();
            assertThat(realm.isBruteForceProtected()).isTrue();
            assertThat(realm.getFailureFactor()).isEqualTo(5);
            assertThat(realm.getPasswordPolicy())
                    .contains("length(12)")
                    .contains("notEmail")
                    .contains("passwordHistory(3)");
            assertThat(realm.getRevokeRefreshToken()).isTrue();
            assertThat(realm.getOfflineSessionMaxLifespanEnabled()).isTrue();
            assertThat(realm.isEventsEnabled()).isTrue();
            assertThat(realm.isAdminEventsEnabled()).isTrue();
            assertThat(admin.realm(REALM).getDefaultDefaultClientScopes().stream()
                            .map(ClientScopeRepresentation::getName))
                    .contains("profile", "email", "roles", "basic")
                    .doesNotContain("offline_access", "web-origins");
            assertThat(admin.realm(REALM).getDefaultOptionalClientScopes().stream()
                            .map(ClientScopeRepresentation::getName))
                    .contains("address", "phone")
                    .doesNotContain("offline_access", "web-origins");

            ClientRepresentation created = new ClientRepresentation();
            created.setClientId("after");
            created.setPublicClient(true);
            try (Response response = admin.realm(REALM).clients().create(created)) {
                assertThat(response.getStatus()).isEqualTo(201);
            }
            String id = admin.realm(REALM)
                    .clients()
                    .findByClientId("after")
                    .getFirst()
                    .getId();
            assertThat(admin.realm(REALM).clients().get(id).getDefaultClientScopes().stream()
                            .map(ClientScopeRepresentation::getName))
                    .doesNotContain("web-origins", "offline_access");
            assertThat(admin.realm(REALM).clients().get(id).getOptionalClientScopes().stream()
                            .map(ClientScopeRepresentation::getName))
                    .doesNotContain("web-origins", "offline_access");
        }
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
