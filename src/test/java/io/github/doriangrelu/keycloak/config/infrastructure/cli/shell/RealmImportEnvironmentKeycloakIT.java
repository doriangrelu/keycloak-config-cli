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
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.KeycloakBuilder;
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

/** {@code realm dry-run} and {@code realm import} with an environment variable: the files of other environments. */
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class RealmImportEnvironmentKeycloakIT {

    private static final GenericContainer<?> KEYCLOAK = AbstractImportIT.KEYCLOAK_CONTAINER;
    private static final String URL = System.getProperty("keycloak.url");
    private static final String ADMIN = KEYCLOAK.getEnvMap().get("KEYCLOAK_ADMIN");
    private static final String ADMIN_PASSWORD = KEYCLOAK.getEnvMap().get("KEYCLOAK_ADMIN_PASSWORD");

    private static final String REALM = "qua-shop";
    private static final String SKIPPED = "Skipped for environment 'qua': 22-clients-perf.qa.yaml (environment 'qa')";

    @TempDir
    Path root;

    @BeforeEach
    @AfterEach
    void removeTheRealm() {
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
        Map<String, String> environment = Map.of("KCC_LOCAL_PASSWORD", ADMIN_PASSWORD);
        return new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withConfiguration(AutoConfigurations.of(SpringShellAutoConfiguration.class))
                .withUserConfiguration(
                        CommandLineConfiguration.class,
                        ShellCommandConfiguration.class,
                        ShellAdaptersConfiguration.class)
                .withBean(EnvironmentVariables.class, () -> environment::get)
                .withPropertyValues(
                        "run.operation=SHELL",
                        "import.environment.variable=env",
                        "shell.root=" + this.root.toString().replace('\\', '/'));
    }

    /** The realm name uses {@code env} with a default: the default never wins over the environment. */
    private void writeShop() throws Exception {
        Path folder = Files.createDirectories(this.root.resolve("shop"));
        String realm = "realm: \"{{env:dev}}-shop\"\n";
        Files.writeString(folder.resolve("00-realm.yaml"), realm + "enabled: true\n", StandardCharsets.UTF_8);
        Files.writeString(
                folder.resolve("20-clients.yaml"),
                realm + "clients:\n  - clientId: app\n    enabled: true\n",
                StandardCharsets.UTF_8);
        Files.writeString(
                folder.resolve("21-clients-test.qua.yaml"),
                realm + "clients:\n  - clientId: qa-tester\n    enabled: true\n",
                StandardCharsets.UTF_8);
        Files.writeString(
                folder.resolve("22-clients-perf.qa.yaml"),
                realm + "clients:\n  - clientId: perf\n    description: \"{{perfOnly}}\"\n",
                StandardCharsets.UTF_8);
    }

    /** What a launch gave: the exit code and what it printed. */
    private record Outcome(int exitCode, String output) {}

    private Outcome script(final ApplicationContext context, final String... lines) throws Exception {
        Path file = this.root.resolve("session.kcc");
        Files.writeString(file, String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
        StringWriter output = new StringWriter();
        ShellLauncher launcher = new ShellLauncher(
                new ShellProperties(this.root, null, null, "shop", file, null),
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
    void theDryRunListsTheSkippedFilesAndAsksNothingForThem() throws Exception {
        writeShop();
        shellContexts().run(context -> {
            Outcome dryRun = script(context, "connect local", "realm dry-run --var env=qua");

            assertThat(dryRun.exitCode()).as(dryRun.output()).isEqualTo(10);
            assertThat(dryRun.output()).contains(SKIPPED).doesNotContain("perfOnly");
        });
        assertThat(realmExists(REALM)).isFalse();
    }

    @Test
    void theImportCreatesOnlyTheClientsOfTheEnvironment() throws Exception {
        writeShop();
        shellContexts().run(context -> {
            Outcome importation = script(context, "connect local", "realm import --apply --var env=qua");

            assertThat(importation.exitCode()).as(importation.output()).isZero();
            assertThat(importation.output()).contains(SKIPPED);
        });
        try (Keycloak admin = admin()) {
            assertThat(admin.realm(REALM).clients().findAll())
                    .extracting(client -> client.getClientId())
                    .contains("app", "qa-tester")
                    .doesNotContain("perf");
        }
    }

    @Test
    void aScriptWithoutEnvironmentFails() throws Exception {
        writeShop();
        shellContexts().run(context -> {
            Outcome outcome = script(context, "connect local", "realm dry-run");

            assertThat(outcome.exitCode()).as(outcome.output()).isEqualTo(2);
            assertThat(outcome.output()).contains("'env'");
        });
        assertThat(realmExists("dev-shop")).isFalse();
    }

    private static boolean realmExists(final String realm) {
        try (Keycloak admin = admin()) {
            return admin.realms().findAll().stream().anyMatch(existing -> realm.equals(existing.getRealm()));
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
