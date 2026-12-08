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

/** The built-in hardening rules for clients, through the shell in script mode. */
class ClientRulesIT {

    private static final String NON_COMPLIANT = """
            clients:
              - clientId: legacy
                directAccessGrantsEnabled: true
                redirectUris:
                  - "http://app.example.org/*"
                defaultClientScopes:
                  - profile
                  - offline_access
            """;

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
        return new Outcome(launcher.getExitCode(), output.toString());
    }

    /** Writes the files of a realm by hand, as an existing project would have them. */
    private void handWrittenRealm(final String clients) throws Exception {
        Path folder = Files.createDirectories(this.root.resolve("demo"));
        Files.writeString(folder.resolve("00-realm.yaml"), "realm: demo\n", StandardCharsets.UTF_8);
        Files.writeString(folder.resolve("20-clients.yaml"), "realm: demo\n" + clients, StandardCharsets.UTF_8);
    }

    private String clientsFile() throws Exception {
        return Files.readString(this.root.resolve("demo/20-clients.yaml"), StandardCharsets.UTF_8);
    }

    @Test
    void everyApplicationTypeIsCreatedWithoutFinding() {
        contexts().run(context -> {
            Outcome outcome = script(
                    context,
                    "realm create --folder demo --realm demo --format yaml",
                    "realm open demo",
                    "client create --id front --type spa --url https://front.example.org --declare-type",
                    "client create --id shop --type web-application --url https://shop.example.org --secret none",
                    "client create --id worker --type service --secret none",
                    "client create --id gateway --type api --secret none",
                    "realm open demo");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output())
                    .contains("✔ Client 'front' written")
                    .contains("✔ Client 'shop' written")
                    .contains("✔ Client 'worker' written")
                    .contains("✔ Client 'gateway' written")
                    .doesNotContain("still to fix")
                    .doesNotContain("[advice]")
                    .doesNotContain("Rule findings:");
        });
    }

    @Test
    void anExistingNonCompliantClientIsReportedNotBlocked() {
        contexts().run(context -> {
            handWrittenRealm(NON_COMPLIANT);

            Outcome opened = script(context, "realm open demo");

            assertThat(opened.exitCode()).as(opened.output()).isZero();
            assertThat(opened.output())
                    .contains("Rule findings:")
                    .contains("client.password-grant.off")
                    .contains("client.redirect-uris.https")
                    .contains("client.scopes.no-offline-or-web-origins");

            Outcome edited = script(context, "realm open demo", "client edit legacy --description \"Old client\"");

            assertThat(edited.exitCode()).as(edited.output()).isZero();
            assertThat(edited.output())
                    .contains("✔ Client 'legacy' written to demo/20-clients.yaml")
                    .contains("[required] client.password-grant.off: ")
                    .contains("[required] client.lightweight-access-token: ")
                    .contains("(still to fix)");
            assertThat(clientsFile()).contains("Old client");
        });
    }

    @Test
    void aChangeOfTypeAppliesTheDefaultsOfTheRules() {
        contexts().run(context -> {
            handWrittenRealm("""
                    clients:
                      - clientId: worker
                        serviceAccountsEnabled: true
                        standardFlowEnabled: false
                        directAccessGrantsEnabled: false
                    """);

            Outcome outcome = script(context, "realm open demo", "client edit worker --type api --secret none");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output())
                    .contains("  Set by the rules: fullScopeAllowed = false")
                    .contains("  Set by the rules: attributes.\"client.use.lightweight.access.token.enabled\" = true");
            assertThat(clientsFile())
                    .contains("fullScopeAllowed: false")
                    .contains("client.use.lightweight.access.token.enabled");
        });
    }

    @Test
    void aChangeThatIntroducesAFailureIsRefused() {
        contexts().run(context -> {
            handWrittenRealm("""
                    clients:
                      - clientId: front
                        fullScopeAllowed: false
                        redirectUris:
                          - "https://front.example.org/*"
                        attributes:
                          client.use.lightweight.access.token.enabled: "true"
                    """);

            Outcome outcome =
                    script(context, "realm open demo", "client edit front --redirect-uris \"https://*.example.org/*\"");

            assertThat(outcome.exitCode()).as(outcome.output()).isEqualTo(2);
            assertThat(outcome.output()).contains("client.redirect-uris.no-wildcard-host");
            assertThat(clientsFile()).doesNotContain("*.example.org");
        });
    }

    @Test
    void aDisabledRuleIsReported() throws Exception {
        handWrittenRealm(NON_COMPLIANT);
        Path rules = this.root.resolve("organisation-rules.yaml");
        Files.writeString(rules, """
                disable:
                  - id: client.password-grant.off
                    for: [legacy]
                    reason: The legacy client still uses the password grant.
                """, StandardCharsets.UTF_8);

        contexts()
                .withPropertyValues("shell.rules=" + rules.toString().replace('\\', '/'))
                .run(context -> {
                    Outcome outcome = script(context, "realm open demo");

                    assertThat(outcome.exitCode()).as(outcome.output()).isZero();
                    assertThat(outcome.output())
                            .contains("Disabled rules:")
                            .contains(
                                    "client.password-grant.off (legacy): The legacy client still uses the password grant.")
                            .doesNotContain("[required] client.password-grant.off");
                });
    }
}
