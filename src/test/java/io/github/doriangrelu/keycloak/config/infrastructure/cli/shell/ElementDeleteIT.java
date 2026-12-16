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
import static org.springframework.shell.test.ShellInputProvider.providerFor;

import io.github.doriangrelu.keycloak.config.application.definition.ReadRealms;
import io.github.doriangrelu.keycloak.config.application.definition.RuleBook;
import io.github.doriangrelu.keycloak.config.infrastructure.cli.CommandLineConfiguration;
import io.github.doriangrelu.keycloak.config.infrastructure.cli.ShellAdaptersConfiguration;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.shell.core.autoconfigure.SpringShellAutoConfiguration;
import org.springframework.shell.core.command.CommandParser;
import org.springframework.shell.core.command.CommandRegistry;
import org.springframework.shell.test.ShellTestClient;

/**
 * The client delete, role delete and group delete commands: through the real launcher in script mode, and through the
 * interactive shell.
 */
class ElementDeleteIT {

    private static final Path FIXTURE = Path.of("src/test/resources/definition/delete/demo");

    @TempDir
    Path root;

    @BeforeEach
    void copyTheRealm() throws IOException {
        Path target = this.root.resolve("demo");
        Files.createDirectories(target);
        try (Stream<Path> files = Files.list(FIXTURE)) {
            for (Path file : files.toList()) {
                Files.copy(file, target.resolve(file.getFileName().toString()));
            }
        }
    }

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

    /** What a script command gave: the exit code and what it printed. */
    private record Outcome(int exitCode, String output) {}

    private static Outcome script(final AssertableApplicationContext context, final String command) {
        StringWriter output = new StringWriter();
        ShellLauncher launcher = new ShellLauncher(
                new ShellProperties(null, null, command, "demo", null, null),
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

    private String read(final String name) throws IOException {
        return Files.readString(this.root.resolve("demo").resolve(name), StandardCharsets.UTF_8);
    }

    /** Every file of the realm, by name. */
    private Map<String, String> files() throws IOException {
        Map<String, String> files = new LinkedHashMap<>();
        try (Stream<Path> paths = Files.list(this.root.resolve("demo"))) {
            for (Path path : paths.sorted().toList()) {
                files.put(path.getFileName().toString(), Files.readString(path, StandardCharsets.UTF_8));
            }
        }
        return files;
    }

    @Test
    void applyDeletesTheClientItsRolesAndItsCitations() {
        contexts().run(context -> {
            Outcome outcome = script(context, "client delete shop-web --apply");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output())
                    .contains("Will be deleted:")
                    .containsPattern("\n  client shop-web +20-clients\\.yaml:3\\R")
                    .containsPattern("\n  roles of shop-web \\(2\\): manager, viewer +30-roles\\.yaml:12\\R")
                    .containsPattern("\n  /team  clientRoles\\.\"shop-web\": manager +40-groups\\.yaml:3\\R")
                    .containsPattern(
                            "\n  shop-admin  composites\\.client\\.\"shop-web\": manager, viewer +30-roles\\.yaml:4\\R")
                    .doesNotContain("Delete these elements?")
                    .doesNotContain("stay declared")
                    .contains("✔ Client 'shop-web' deleted: 3 files written");
            assertThat(read("20-clients.yaml")).doesNotContain("shop-web").contains("shop-api");
            assertThat(read("30-roles.yaml")).doesNotContain("shop-web").contains("shop-admin");
            assertThat(read("40-groups.yaml")).doesNotContain("shop-web").contains("team");
        });
    }

    @Test
    void withoutApplyNothingIsWritten() throws IOException {
        Map<String, String> before = files();
        contexts().run(context -> {
            Outcome outcome = script(context, "client delete shop-web");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output()).contains("Will be deleted:").contains("Delete these elements?");
            assertThat(outcome.output().stripTrailing()).endsWith("Nothing written: run again with --apply");
            assertThat(files()).isEqualTo(before);
        });
    }

    @Test
    void aSessionAnsweringNoWritesNothing() throws IOException {
        Map<String, String> before = files();
        contexts().run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));
            shell.sendCommand("realm open demo");

            String output = String.join(
                    "\n",
                    shell.sendCommand(providerFor("client delete shop-web")
                                    .withInput("n")
                                    .build())
                            .lines());

            assertThat(output).contains("Nothing written: run again with --apply");
            assertThat(files()).isEqualTo(before);
        });
    }

    @Test
    void aSessionAnsweringYesDeletes() {
        contexts().run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));
            shell.sendCommand("realm open demo");

            String output = String.join(
                    "\n",
                    shell.sendCommand(providerFor("group delete /team/leads")
                                    .withInput("y")
                                    .build())
                            .lines());

            assertThat(output).contains("✔ Group '/team/leads' deleted: 1 file written");
            assertThat(read("40-groups.yaml")).doesNotContain("leads").contains("team");
        });
    }

    @Test
    void aCitationToHandleByHandRefusesTheDeletion() throws IOException {
        Path links = this.root.resolve("demo/50-links.yaml");
        Files.writeString(
                links,
                Files.readString(links, StandardCharsets.UTF_8)
                        + "identityProviderMappers:\n"
                        + "  - name: to-manager\n"
                        + "    identityProviderAlias: corp\n"
                        + "    config:\n"
                        + "      role: shop-web.manager\n",
                StandardCharsets.UTF_8);
        Map<String, String> before = files();
        contexts().run(context -> {
            Outcome outcome = script(context, "client delete shop-web --apply");

            assertThat(outcome.exitCode()).isEqualTo(2);
            assertThat(outcome.output())
                    .contains("Client 'shop-web' cannot be deleted: handle these citations by hand first")
                    .contains("identity provider mapper to-manager")
                    .doesNotContain("Delete these elements?")
                    .doesNotContain("Will be deleted:")
                    .doesNotContain("✔");
            assertThat(files()).isEqualTo(before);
        });
    }

    @Test
    void theLastGroupLeavesAnEmptyListAndSaysSo() {
        contexts().run(context -> {
            Outcome outcome = script(context, "group delete /team --apply");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output())
                    .containsPattern("\n  group /team +40-groups\\.yaml:3\\R")
                    .containsPattern("\n  sub-group /team/leads +40-groups\\.yaml:8\\R")
                    .containsPattern("\n  alice  groups: /team +50-links\\.yaml:3\\R")
                    .contains("The groups stay declared (groups: []): at the next import, Keycloak keeps no group"
                            + " missing from the files.")
                    .contains("✔ Group '/team' deleted: 2 files written");
            assertThat(read("40-groups.yaml")).doesNotContain("team").contains("groups: []");
            assertThat(read("50-links.yaml")).doesNotContain("/team").contains("alice");
        });
    }

    @Test
    void roleDeleteRemovesAClientRoleAndItsCitations() {
        contexts().run(context -> {
            Outcome outcome = script(context, "role delete manager --client shop-web --apply");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output())
                    .containsPattern("\n  role manager of client shop-web +30-roles\\.yaml:12\\R")
                    .containsPattern(
                            "\n  shop-admin  composites\\.client\\.\"shop-web\": manager +30-roles\\.yaml:4\\R")
                    .containsPattern("\n  /team  clientRoles\\.\"shop-web\": manager +40-groups\\.yaml:3\\R")
                    .contains("✔ Role 'manager' of client 'shop-web' deleted: 2 files written");
            assertThat(read("30-roles.yaml")).doesNotContain("manager").contains("viewer");
            assertThat(read("40-groups.yaml")).doesNotContain("manager");
        });
    }

    @Test
    void aColouredSessionPaintsThePlanAndTheResult() {
        ShellStyle style = ShellStyle.of(true, false, StandardCharsets.UTF_8);
        contexts().run(context -> {
            context.getBean(ShellSession.class).useStyle(style);
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));
            shell.sendCommand("realm open demo");

            String output = String.join(
                    "\n",
                    shell.sendCommand("role delete viewer --client shop-web --apply")
                            .lines());

            assertThat(output)
                    .contains(style.paint(Tone.TITLE, "Will be deleted:"))
                    .contains(style.paint(Tone.SUCCESS, "✔ Role '")
                            + style.paint(Tone.NAME, "viewer")
                            + style.paint(Tone.SUCCESS, "' of client 'shop-web' deleted: 1 file written"));
        });
    }
}
