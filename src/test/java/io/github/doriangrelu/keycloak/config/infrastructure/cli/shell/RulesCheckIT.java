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

import io.github.doriangrelu.keycloak.config.application.definition.ReadRealms;
import io.github.doriangrelu.keycloak.config.application.definition.RuleBook;
import io.github.doriangrelu.keycloak.config.infrastructure.cli.CommandLineConfiguration;
import io.github.doriangrelu.keycloak.config.infrastructure.cli.ShellAdaptersConfiguration;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.shell.core.autoconfigure.SpringShellAutoConfiguration;
import org.springframework.shell.core.command.CommandParser;
import org.springframework.shell.core.command.CommandRegistry;

class RulesCheckIT {

    @TempDir
    Path root;

    private ApplicationContextRunner contexts() {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(SpringShellAutoConfiguration.class))
                .withUserConfiguration(
                        CommandLineConfiguration.class,
                        ShellCommandConfiguration.class,
                        ShellAdaptersConfiguration.class)
                .withPropertyValues(
                        "run.operation=SHELL",
                        "shell.root=" + this.root.toString().replace('\\', '/'));
    }

    private record Outcome(int exitCode, String output) {}

    private Outcome script(final AssertableApplicationContext context, final String... lines) throws Exception {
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
                context.getBean(InteractiveRunners.class),
                new PrintWriter(output, true),
                context.getBean(ConnectionCommands.class));
        launcher.run(new DefaultApplicationArguments());
        return new Outcome(launcher.getExitCode(), output.toString().replace("\r\n", "\n"));
    }

    private Path file(final String name, final String content) throws Exception {
        Path folder = Files.createDirectories(this.root.resolve("demo"));
        return Files.writeString(folder.resolve(name), content, StandardCharsets.UTF_8);
    }

    @Test
    void aMinimalRealmListsItsFindingsWithTheirMarks() {
        contexts().run(context -> {
            Path realm = file("00-realm.yaml", "realm: demo\nenabled: true\n");
            byte[] before = Files.readAllBytes(realm);

            Outcome outcome = script(context, "realm open demo", "rules check");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output())
                    .contains("  realm\n")
                    .contains("    [required] realm.brute-force (fixable): ")
                    .contains("    [required] realm.default-scopes.no-offline-or-web-origins (fixable): ");
            assertThat(Files.readAllBytes(realm)).isEqualTo(before);
        });
    }

    @Test
    void aWildcardRedirectUriIsByHand() {
        contexts().run(context -> {
            file("00-realm.yaml", "realm: demo\nenabled: true\n");
            file("20-clients.yaml", """
                    realm: demo
                    clients:
                      - clientId: shop-web
                        redirectUris:
                          - "*"
                    """);

            Outcome outcome = script(context, "realm open demo", "rules check");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            String output = outcome.output();
            int element = output.indexOf("  20-clients.yaml:3 shop-web\n");
            assertThat(element).as(output).isPositive();
            assertThat(output.indexOf("    [required] client.redirect-uris.no-wildcard (by hand): "))
                    .as(output)
                    .isGreaterThan(element);
        });
    }

    @Test
    void aWeakPasswordPolicyIsByHand() {
        contexts().run(context -> {
            file("00-realm.yaml", "realm: demo\nenabled: true\npasswordPolicy: \"length(8)\"\n");

            Outcome outcome = script(context, "realm open demo", "rules check");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output()).contains("    [advice] realm.password-policy (by hand): ");
        });
    }

    @Test
    void theDisabledRulesComeFirst() {
        contexts()
                .withPropertyValues("shell.rules=src/test/resources/rules/disable-pkce.yaml")
                .run(context -> {
                    file("00-realm.yaml", "realm: demo\nenabled: true\n");

                    Outcome outcome = script(context, "realm open demo", "rules check");

                    String output = outcome.output();
                    assertThat(outcome.exitCode()).as(output).isZero();
                    // realm open shows them too: the lines of rules check come last
                    String checked = output.substring(output.lastIndexOf("Disabled rules:\n"));
                    assertThat(checked)
                            .contains("  group.defined-roles (all): Roles are managed elsewhere.")
                            .contains("Rule findings:")
                            .contains("(fixable)");
                    assertThat(checked.indexOf("group.defined-roles")).isLessThan(checked.indexOf("Rule findings:"));
                });
    }

    @Test
    void aPlaceholderIsListedAsNotChecked() {
        contexts().run(context -> {
            file("00-realm.yaml", "realm: demo\nenabled: true\nsslRequired: \"{{ssl}}\"\n");

            Outcome outcome = script(context, "realm open demo", "rules check");

            String output = outcome.output();
            assertThat(outcome.exitCode()).as(output).isZero();
            assertThat(output).contains("Not checked (placeholders):\n  realm  realm.ssl-required\n");
            assertThat(output.indexOf("Not checked (placeholders):")).isGreaterThan(output.indexOf("Rule findings:"));
            assertThat(output).doesNotContain("realm.ssl-required (");
        });
    }

    @Test
    void aCompliantRealmSaysNoRuleFinding() {
        contexts().run(context -> {
            Outcome outcome = script(context, "realm create --folder demo --realm demo --format yaml", "rules check");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output())
                    .endsWith("No rule finding\n")
                    .doesNotContain("Rule findings:")
                    .doesNotContain("Not checked");
        });
    }

    @Test
    void theSummaryCountsFixableAndByHand() {
        contexts().run(context -> {
            file("00-realm.yaml", """
                    realm: demo
                    enabled: true
                    bruteForceProtected: true
                    failureFactor: 5
                    passwordPolicy: "length(8)"
                    refreshTokenMaxReuse: 0
                    revokeRefreshToken: true
                    offlineSessionMaxLifespanEnabled: true
                    eventsEnabled: true
                    adminEventsEnabled: true
                    defaultDefaultClientScopes:
                      - profile
                      - offline_access
                    """);
            file("20-clients.yaml", """
                    realm: demo
                    clients:
                      - clientId: shop-web
                        redirectUris:
                          - "*"
                    """);

            Outcome outcome = script(context, "realm open demo", "rules check");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output()).endsWith("\n7 findings: 4 fixable, 3 by hand\n");
        });
    }

    @Test
    void requiredFindingsComeBeforeAdviceUnderOneElement() {
        contexts().run(context -> {
            file("00-realm.yaml", "realm: demo\nenabled: true\n");

            Outcome outcome = script(context, "realm open demo", "rules check");

            String output = outcome.output();
            String checked = output.substring(output.lastIndexOf("Rule findings:\n"));
            assertThat(checked.lastIndexOf("[required]")).isLessThan(checked.indexOf("[advice]"));
        });
    }

    @Test
    void aRealmWithOnlyPlaceholderFindingsEndsWithNoRuleFinding() {
        contexts().run(context -> {
            script(context, "realm create --folder demo --realm demo --format yaml");
            Path realm = this.root.resolve("demo").resolve("00-realm.yaml");
            Files.writeString(
                    realm,
                    Files.readString(realm, StandardCharsets.UTF_8) + "sslRequired: \"{{ssl}}\"\n",
                    StandardCharsets.UTF_8);

            Outcome outcome = script(context, "realm open demo", "rules check");

            String output = outcome.output();
            String checked = output.substring(output.lastIndexOf("Not checked (placeholders):\n"));
            assertThat(output).as(output).endsWith("No rule finding\n");
            assertThat(checked).startsWith("Not checked (placeholders):\n  realm  realm.ssl-required\n");
            assertThat(checked).doesNotContain("Rule findings:");
        });
    }

    @Test
    void withoutAnOpenedRealmTheCommandFails() {
        contexts().run(context -> {
            Outcome outcome = script(context, "rules check");

            assertThat(outcome.exitCode()).as(outcome.output()).isEqualTo(2);
            assertThat(outcome.output()).contains("No realm opened");
        });
    }
}
