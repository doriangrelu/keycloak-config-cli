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
import java.net.HttpURLConnection;
import java.net.URI;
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
import org.keycloak.representations.idm.ClientRepresentation;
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
 * The built-in hardening rules for clients against a real Keycloak: the attribute names they use are Keycloak's, and the
 * clients the shell creates with their defaults import without change.
 */
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class ClientRulesKeycloakIT {

    private static final GenericContainer<?> KEYCLOAK = AbstractImportIT.KEYCLOAK_CONTAINER;
    private static final String URL = System.getProperty("keycloak.url");
    private static final String ADMIN = KEYCLOAK.getEnvMap().get("KEYCLOAK_ADMIN");
    private static final String ADMIN_PASSWORD = KEYCLOAK.getEnvMap().get("KEYCLOAK_ADMIN_PASSWORD");

    private static final String REALM = "shell-client-rules-it";
    private static final String API_REALM = "shell-client-attributes-it";

    @TempDir
    Path root;

    @BeforeAll
    @AfterAll
    static void removeTheRealms() {
        try (Keycloak admin = admin()) {
            admin.realms().findAll().stream()
                    .filter(realm -> List.of(REALM, API_REALM).contains(realm.getRealm()))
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
    void theAttributeNamesAreKeycloaks() throws Exception {
        try (Keycloak admin = admin()) {
            RealmRepresentation realm = new RealmRepresentation();
            realm.setRealm(API_REALM);
            realm.setEnabled(true);
            admin.realms().create(realm);

            ClientRepresentation client = new ClientRepresentation();
            client.setClientId("attributes");
            client.setPublicClient(true);
            client.setAttributes(Map.of(
                    "oauth2.device.authorization.grant.enabled", "true",
                    "oidc.ciba.grant.enabled", "true",
                    "client.use.lightweight.access.token.enabled", "true",
                    "post.logout.redirect.uris", "https://app.example.org/bye##https://app.example.org/out"));
            try (Response response = admin.realm(API_REALM).clients().create(client)) {
                assertThat(response.getStatus()).isEqualTo(201);
            }

            ClientRepresentation read = admin.realm(API_REALM)
                    .clients()
                    .findByClientId("attributes")
                    .getFirst();
            assertThat(read.getAttributes())
                    .containsEntry("oauth2.device.authorization.grant.enabled", "true")
                    .containsEntry("oidc.ciba.grant.enabled", "true")
                    .containsEntry("client.use.lightweight.access.token.enabled", "true")
                    .containsEntry(
                            "post.logout.redirect.uris", "https://app.example.org/bye##https://app.example.org/out");
            assertThat(read.isFullScopeAllowed()).isTrue();

            ClientRepresentation control = new ClientRepresentation();
            control.setClientId("control");
            control.setPublicClient(true);
            try (Response response = admin.realm(API_REALM).clients().create(control)) {
                assertThat(response.getStatus()).isEqualTo(201);
            }
            assertThat(deviceAuthorizationStatus("attributes")).isEqualTo(200);
            assertThat(deviceAuthorizationStatus("control")).isEqualTo(400);
        }
    }

    @Test
    void createdClientsImportWithoutChange() throws Exception {
        shellContexts().run(context -> {
            Outcome outcome = script(
                    context,
                    "realm create --folder " + REALM + " --realm " + REALM + " --format yaml",
                    "realm open " + REALM,
                    "client create --id front --type spa --url https://front.example.org --declare-type",
                    "client create --id shop --type web-application --url https://shop.example.org --secret none",
                    "client create --id worker --type service --secret none",
                    "client create --id gateway --type api --secret none",
                    "connect local",
                    "realm import --apply",
                    "realm dry-run");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output())
                    .contains("Realm '" + REALM + "' imported on local: ")
                    .contains("Dry run: no change pending.");
        });
        try (Keycloak admin = admin()) {
            for (String clientId : List.of("front", "shop", "worker", "gateway")) {
                ClientRepresentation client =
                        admin.realm(REALM).clients().findByClientId(clientId).getFirst();
                assertThat(client.isFullScopeAllowed()).as(clientId).isFalse();
                assertThat(client.getAttributes())
                        .as(clientId)
                        .containsEntry("client.use.lightweight.access.token.enabled", "true");
            }
            assertThat(admin.realm(REALM)
                            .clients()
                            .findByClientId("front")
                            .getFirst()
                            .getAttributes())
                    .containsEntry("pkce.code.challenge.method", "S256");
            assertThat(admin.realm(REALM)
                            .clients()
                            .findByClientId("shop")
                            .getFirst()
                            .getAttributes())
                    .containsEntry("pkce.code.challenge.method", "S256");
        }
    }

    /** What the device authorization endpoint answers: 200 when the client has the device grant turned on. */
    private static int deviceAuthorizationStatus(final String clientId) throws Exception {
        HttpURLConnection connection =
                (HttpURLConnection) URI.create(URL + "/realms/" + API_REALM + "/protocol/openid-connect/auth/device")
                        .toURL()
                        .openConnection();
        connection.setRequestMethod("POST");
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        connection.getOutputStream().write(("client_id=" + clientId).getBytes(StandardCharsets.UTF_8));
        try {
            return connection.getResponseCode();
        } finally {
            connection.disconnect();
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
