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
import java.nio.file.attribute.FileTime;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.shell.core.InputReader;
import org.springframework.shell.core.autoconfigure.SpringShellAutoConfiguration;
import org.springframework.shell.core.command.CommandContext;
import org.springframework.shell.core.command.CommandParser;
import org.springframework.shell.core.command.CommandRegistry;
import org.springframework.shell.core.command.ParsedInput;

class RulesFixIT {

    private static final String MINIMAL = "realm: demo\nenabled: true\n";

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

    /** {@code rules fix} in a session out of a terminal: the answers are read one by one. */
    private static String session(final AssertableApplicationContext context, final String... answers) {
        Deque<String> pending = new ArrayDeque<>(Arrays.asList(answers));
        InputReader reader = new InputReader() {
            @Override
            public String readInput() {
                return pending.poll();
            }

            @Override
            public String readInput(final String prompt) {
                return pending.poll();
            }
        };
        context.getBean(ShellSession.class).open("demo");
        StringWriter output = new StringWriter();
        PrintWriter writer = new PrintWriter(output, true);
        String result = context.getBean(RuleCommands.class)
                .fix(
                        new CommandContext(
                                new ParsedInput("rules", List.of("fix"), List.of(), List.of()),
                                new CommandRegistry(Set.of()),
                                writer,
                                reader),
                        null,
                        null,
                        false);
        writer.println(result);
        return output.toString().replace("\r\n", "\n");
    }

    /** The output of the last command, {@code rules fix}. */
    private static String fixed(final Outcome outcome) {
        return outcome.output().substring(outcome.output().lastIndexOf("> rules fix"));
    }

    private Path file(final String name, final String content) throws Exception {
        Path folder = Files.createDirectories(this.root.resolve("demo"));
        return Files.writeString(folder.resolve(name), content, StandardCharsets.UTF_8);
    }

    private static String read(final Path file) throws Exception {
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    private static final String CUSTOM_CLIENT = """
            realm: demo
            clients:
              - clientId: shop-web
                publicClient: true
                standardFlowEnabled: true
                implicitFlowEnabled: true
                directAccessGrantsEnabled: false
                serviceAccountsEnabled: false
            """;

    @Test
    void withoutApplyTheScriptShowsThePlanAndWritesNothing() {
        contexts().run(context -> {
            Path realm = file("00-realm.yaml", MINIMAL);
            byte[] before = Files.readAllBytes(realm);

            Outcome outcome = script(context, "realm open demo", "rules fix");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output())
                    .contains("Fixes:\n")
                    .contains("  realm  bruteForceProtected: (absent) -> true  (realm.brute-force)\n")
                    .endsWith("Nothing written: run again with --apply\n");
            assertThat(Files.readAllBytes(realm)).isEqualTo(before);
        });
    }

    @Test
    void applyWritesTheFixesAndSaysWhatRemains() {
        contexts().run(context -> {
            Path realm = file("00-realm.yaml", MINIMAL);

            Outcome outcome = script(context, "realm open demo", "rules fix --apply");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output())
                    .contains("  realm  bruteForceProtected: (absent) -> true  (realm.brute-force)\n")
                    .contains(" fixes written to 00-realm.yaml\n")
                    .contains("  Still to fix: ");
            assertThat(read(realm))
                    .contains("bruteForceProtected: true")
                    .contains("defaultDefaultClientScopes:")
                    .contains("defaultOptionalClientScopes:");
            // the failure factor is checked once the brute force protection is on: the second pass proposes it
            assertThat(outcome.output()).doesNotContain("(realm.brute-force.failure-factor)");
            assertThat(script(context, "realm open demo", "rules fix").output())
                    .contains("(realm.brute-force.failure-factor)");
        });
    }

    @Test
    void theLineAnnouncesTheTypeChange() {
        contexts().run(context -> {
            file("00-realm.yaml", MINIMAL);
            Path clients = file("20-clients.yaml", CUSTOM_CLIENT);

            Outcome outcome = script(context, "realm open demo", "rules fix --rule client.implicit-flow.off --apply");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output())
                    .contains("  shop-web  implicitFlowEnabled: true -> false  (client.implicit-flow.off)"
                            + "  type: custom -> spa\n");
            // the defaults of the new type are not written in the same pass
            assertThat(read(clients)).contains("implicitFlowEnabled: false").doesNotContain("pkce");
            assertThat(script(context, "realm open demo", "rules fix").output()).contains("(client.spa.pkce)");
        });
    }

    @Test
    void aClientInTwoFilesIsFixedInBoth() {
        contexts().run(context -> {
            file("00-realm.yaml", MINIMAL);
            Path common = file("20-clients.yaml", CUSTOM_CLIENT);
            Path qua = file("20-clients.qua.yaml", CUSTOM_CLIENT);

            Outcome outcome = script(context, "realm open demo", "rules fix --rule client.implicit-flow.off --apply");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output().lines().filter(line -> line.contains("(client.implicit-flow.off)")))
                    .containsExactly("  shop-web  implicitFlowEnabled: true -> false  (client.implicit-flow.off)"
                            + "  type: custom -> spa  in 20-clients.qua.yaml, 20-clients.yaml");
            assertThat(read(common)).contains("implicitFlowEnabled: false");
            assertThat(read(qua)).contains("implicitFlowEnabled: false");
        });
    }

    @Test
    void aWildcardRedirectUriIsListedByHand() {
        contexts().run(context -> {
            file("00-realm.yaml", MINIMAL);
            file("20-clients.yaml", """
                    realm: demo
                    clients:
                      - clientId: shop-web
                        redirectUris:
                          - "*"
                    """);

            Outcome outcome = script(context, "realm open demo", "rules fix");

            String output = outcome.output();
            assertThat(outcome.exitCode()).as(output).isZero();
            int byHand = output.indexOf("To fix by hand:\n");
            assertThat(byHand).as(output).isGreaterThan(output.indexOf("Fixes:\n"));
            assertThat(output.indexOf("shop-web  [required] client.redirect-uris.no-wildcard: "))
                    .as(output)
                    .isGreaterThan(byHand);
        });
    }

    @Test
    void severityAndRepeatedRuleRestrictTheFixes() {
        contexts().run(context -> {
            file("00-realm.yaml", MINIMAL);

            // realm open lists the findings too: only the lines of rules fix count
            String advice = fixed(script(context, "realm open demo", "rules fix --severity advice"));
            String repeated =
                    fixed(script(context, "realm open demo", "rules fix --rule realm.brute-force --rule realm.events"));
            String separated =
                    fixed(script(context, "realm open demo", "rules fix --rule realm.brute-force,realm.events"));

            assertThat(advice).contains("(realm.events)").doesNotContain("(realm.brute-force)");
            for (String output : List.of(repeated, separated)) {
                assertThat(output.lines().filter(line -> line.startsWith("  realm  ")))
                        .as(output)
                        .hasSize(2)
                        .anyMatch(line -> line.endsWith("(realm.brute-force)"))
                        .anyMatch(line -> line.endsWith("(realm.events)"));
                assertThat(output).doesNotContain("To fix by hand:");
            }
        });
    }

    @Test
    void anUnknownRuleOrSeverityFails() {
        contexts().run(context -> {
            file("00-realm.yaml", MINIMAL);

            Outcome rule = script(context, "realm open demo", "rules fix --rule realm.nope");
            Outcome severity = script(context, "realm open demo", "rules fix --severity high");

            assertThat(rule.exitCode()).as(rule.output()).isEqualTo(2);
            assertThat(rule.output()).contains("realm.nope");
            assertThat(severity.exitCode()).as(severity.output()).isEqualTo(2);
            assertThat(severity.output()).contains("high");
        });
    }

    @Test
    void anUnformattedFileIsRefused() {
        contexts().run(context -> {
            Path realm = file("00-realm.yaml", "realm:   demo\n\n\nenabled: true\n");
            byte[] before = Files.readAllBytes(realm);

            Outcome outcome = script(context, "realm open demo", "rules fix --apply");

            assertThat(outcome.exitCode()).as(outcome.output()).isEqualTo(2);
            assertThat(outcome.output()).contains("Run 'realm format' first: 00-realm.yaml");
            assertThat(Files.readAllBytes(realm)).isEqualTo(before);
        });
    }

    @Test
    void aCompliantRealmSaysNothingToFix() {
        contexts().run(context -> {
            Outcome outcome = script(context, "realm create --folder demo --realm demo --format yaml", "rules fix");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output()).endsWith("Nothing to fix\n");
        });
    }

    @Test
    void withoutAnOpenedRealmTheCommandFails() {
        contexts().run(context -> {
            Outcome outcome = script(context, "rules fix");

            assertThat(outcome.exitCode()).as(outcome.output()).isEqualTo(2);
            assertThat(outcome.output()).contains("No realm opened");
        });
    }

    @Test
    void aSessionWritesOnlyTheNumbersAnswered() {
        contexts().run(context -> {
            Path realm = file("00-realm.yaml", MINIMAL);

            // choice 1 is realm.brute-force, by the order of the base rules
            String output = session(context, "1");

            assertThat(output)
                    .contains("Fixes to apply")
                    .contains("  1. realm  bruteForceProtected: (absent) -> true  (realm.brute-force)")
                    .contains("1 fix written to 00-realm.yaml");
            assertThat(read(realm)).contains("bruteForceProtected: true").doesNotContain("defaultDefaultClientScopes");
        });
    }

    @Test
    void aSessionThatUnchecksEverythingWritesNothing() {
        contexts().run(context -> {
            Path realm = file("00-realm.yaml", MINIMAL);
            FileTime modified = Files.getLastModifiedTime(realm);
            byte[] before = Files.readAllBytes(realm);

            String output = session(context, "-");

            assertThat(output).endsWith("Nothing written\n");
            assertThat(Files.readAllBytes(realm)).isEqualTo(before);
            assertThat(Files.getLastModifiedTime(realm)).isEqualTo(modified);
        });
    }
}
