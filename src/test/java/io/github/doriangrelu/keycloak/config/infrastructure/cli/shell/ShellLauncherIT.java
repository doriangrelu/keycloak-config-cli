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
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.shell.core.autoconfigure.SpringShellAutoConfiguration;
import org.springframework.shell.core.command.CommandParser;
import org.springframework.shell.core.command.CommandRegistry;

/** The SHELL operation (ADR-008): a session or one command, and never a shell for the other operations. */
class ShellLauncherIT {

    @TempDir
    Path root;

    private final ApplicationContextRunner contexts = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(SpringShellAutoConfiguration.class))
            .withUserConfiguration(
                    CommandLineConfiguration.class, ShellCommandConfiguration.class, ShellAdaptersConfiguration.class);

    @Test
    void importModeRegistersAnInactiveShellRunner() {
        this.contexts.withPropertyValues("run.operation=IMPORT").run(context -> {
            ApplicationRunner runner = context.getBean("springShellApplicationRunner", ApplicationRunner.class);

            assertThat(runner).isNotInstanceOf(ShellLauncher.class);
            runner.run(new DefaultApplicationArguments());
        });
    }

    @Test
    void normalizeModeRegistersAnInactiveShellRunner() {
        this.contexts.withPropertyValues("run.operation=NORMALIZE").run(context -> {
            ApplicationRunner runner = context.getBean("springShellApplicationRunner", ApplicationRunner.class);

            assertThat(runner).isNotInstanceOf(ShellLauncher.class);
            runner.run(new DefaultApplicationArguments());
        });
    }

    @Test
    void theOperationIsCaseInsensitive() {
        this.contexts
                .withPropertyValues("run.operation=shell")
                .run(context -> assertThat(context.getBean("springShellApplicationRunner"))
                        .isInstanceOf(ShellLauncher.class));
    }

    @Test
    void shellModeRegistersTheLauncher() {
        this.contexts
                .withPropertyValues("run.operation=SHELL")
                .run(context -> assertThat(context.getBean("springShellApplicationRunner"))
                        .isInstanceOf(ShellLauncher.class));
    }

    @Test
    void scriptModeRunsOneCommandAndExits() {
        this.contexts.withPropertyValues("run.operation=SHELL").run(context -> {
            StringWriter output = new StringWriter();
            ShellLauncher launcher = launcher(context, "help", output);

            launcher.run(new DefaultApplicationArguments());

            assertThat(launcher.getExitCode()).isZero();
            assertThat(output.toString()).contains("help");
        });
    }

    @Test
    void theHelpOfTheShellReplacesTheOneOfSpringShell() {
        this.contexts.withPropertyValues("run.operation=SHELL").run(context -> {
            StringWriter output = new StringWriter();
            ShellLauncher launcher = launcher(context, "help", output);

            launcher.run(new DefaultApplicationArguments());

            CommandRegistry registry = context.getBean(CommandRegistry.class);
            assertThat(registry.getCommandByName("help")).isInstanceOf(ShellHelp.class);
            assertThat(registry.getCommands().stream()
                            .filter(command -> command.getName().equals("help")))
                    .hasSize(1);
            assertThat(output.toString()).contains("AVAILABLE COMMANDS");
        });
    }

    @Test
    void scriptModeUnknownCommandIsInvalidConfiguration() {
        this.contexts.withPropertyValues("run.operation=SHELL").run(context -> {
            ShellLauncher launcher = launcher(context, "nope", new StringWriter());

            launcher.run(new DefaultApplicationArguments());

            assertThat(launcher.getExitCode()).isEqualTo(2);
        });
    }

    @Test
    void anUnknownDisabledRuleStopsTheShell() {
        this.contexts
                .withPropertyValues("run.operation=SHELL", "shell.rules=src/test/resources/rules/unknown-disabled.yaml")
                .run(context -> {
                    StringWriter output = new StringWriter();
                    ShellLauncher launcher = launcher(context, "help", output);

                    launcher.run(new DefaultApplicationArguments());

                    assertThat(launcher.getExitCode()).isEqualTo(2);
                    assertThat(output.toString()).contains("Unknown rule");
                });
    }

    /** What a launch gave: the exit code and what it printed. */
    private record Outcome(int exitCode, String output) {}

    private Outcome launch(
            final ApplicationContext context, final String command, final String realm, final Path script) {
        StringWriter output = new StringWriter();
        ShellLauncher launcher = new ShellLauncher(
                new ShellProperties(this.root, null, command, realm, script, null),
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

    private Path script(final String... lines) throws Exception {
        Path file = this.root.resolve("session.kcc");
        Files.write(file, String.join("\n", lines).getBytes(StandardCharsets.UTF_8));
        return file;
    }

    private ApplicationContextRunner shellContexts() {
        return this.contexts.withPropertyValues(
                "run.operation=SHELL",
                "shell.root=" + this.root.toString().replace('\\', '/'),
                "shell.rules=src/test/resources/rules/disable-default-roles.yaml");
    }

    @Test
    void aScriptRunsItsCommandsInOneSession() {
        shellContexts().run(context -> {
            Path file = script(
                    "realm create --folder demo --realm demo --format yaml",
                    "client create --id svc --name S --description d --type service --secret none --declare-type",
                    "role create --name admin --declare-type");

            Outcome outcome = launch(context, null, null, file);

            assertThat(outcome.exitCode()).isZero();
            assertThat(outcome.output()).contains("> realm create --folder demo --realm demo --format yaml");
            assertThat(this.root.resolve("demo/20-clients.yaml")).exists();
            assertThat(this.root.resolve("demo/30-roles.yaml")).exists();
        });
    }

    @Test
    void aFailingCommandStopsTheScript() {
        shellContexts().run(context -> {
            Path file = script(
                    "realm create --folder demo --realm demo --format yaml",
                    "client create --id front --name F --description d --type spa --url https://a"
                            + " --redirect-uris * --web-origins \"-\" --declare-type",
                    "role create --name admin --declare-type");

            Outcome outcome = launch(context, null, null, file);

            assertThat(outcome.exitCode()).isEqualTo(2);
            assertThat(outcome.output())
                    .contains("client.redirect-uris.no-wildcard")
                    .contains("Stopped at line 2: client create");
            assertThat(this.root.resolve("demo/30-roles.yaml")).doesNotExist();
        });
    }

    @Test
    void aScriptWritesNoEscapeSequence() {
        shellContexts().run(context -> {
            Path file = script(
                    "realm create --folder demo --realm demo --format yaml",
                    "client create --id svc --name S --description d --type service --secret none --declare-type",
                    "client list",
                    "client edit nope --name N");

            Outcome outcome = launch(context, null, null, file);

            assertThat(outcome.exitCode()).isEqualTo(2);
            assertThat(outcome.output())
                    .doesNotContain("\u001b")
                    .contains("✔ ")
                    .contains("Client 'nope' does not exist")
                    .doesNotContain("Unable to run command");
        });
    }

    @Test
    void aScriptOnAConsoleThatIsNotUtf8WritesLettersInsteadOfSymbols() {
        shellContexts().run(context -> {
            Path file = script("realm create --folder demo --realm demo --format yaml", "client edit nope --name N");
            PrintStream original = System.out;
            Outcome outcome;
            try {
                System.setOut(new PrintStream(new ByteArrayOutputStream(), true, "windows-1252"));
                outcome = launch(context, null, null, file);
            } finally {
                System.setOut(original);
            }

            assertThat(outcome.output())
                    .contains("OK ")
                    .contains("Client 'nope' does not exist")
                    .doesNotContain("✔")
                    .doesNotContain("✖");
        });
    }

    @Test
    void commentsAndBlankLinesAreSkipped() {
        shellContexts().run(context -> {
            Path file = script("# a comment", "", "   ", "  help  ");

            Outcome outcome = launch(context, null, null, file);

            assertThat(outcome.exitCode()).isZero();
            assertThat(outcome.output()).contains("> help").doesNotContain("> #");
        });
    }

    @Test
    void aScriptWithoutCommandSaysSo() {
        shellContexts().run(context -> {
            Path file = script("# nothing", "");

            Outcome outcome = launch(context, null, null, file);

            assertThat(outcome.exitCode()).isZero();
            assertThat(outcome.output()).contains("No command in " + file);
        });
    }

    @Test
    void aMissingScriptFails() {
        shellContexts().run(context -> {
            Outcome outcome = launch(context, null, null, this.root.resolve("absent.kcc"));

            assertThat(outcome.exitCode()).isEqualTo(2);
            assertThat(outcome.output()).contains("absent.kcc");
        });
    }

    @Test
    void commandAndScriptTogetherFail() {
        shellContexts().run(context -> {
            Outcome outcome = launch(context, "help", null, script("help"));

            assertThat(outcome.exitCode()).isEqualTo(2);
            assertThat(outcome.output()).contains("shell.command and shell.script cannot be used together");
        });
    }

    @Test
    void theRealmPropertyOpensTheRealm() {
        shellContexts()
                .run(context -> assertThat(
                                launch(context, "realm create --folder demo --realm demo --format yaml", null, null)
                                        .exitCode())
                        .isZero());

        // a fresh context: its session has no opened realm, only shell.realm can give one
        shellContexts().run(context -> {
            Outcome without = launch(context, "client list", null, null);
            assertThat(without.exitCode()).isEqualTo(2);
        });
        shellContexts().run(context -> {
            Outcome outcome = launch(context, "client list", "demo", null);

            assertThat(outcome.exitCode()).isZero();
            assertThat(context.getBean(ShellSession.class).openedRealm()).contains("demo");
        });
    }

    @Test
    void aBlankScriptIsNoScript() {
        assertThat(new ShellProperties(null, null, null, null, Path.of(""), null).getScript())
                .isEmpty();
    }

    @Test
    void anUnknownRealmPropertyFails() {
        shellContexts().run(context -> {
            Outcome outcome = launch(context, "help", "nope", null);

            assertThat(outcome.exitCode()).isEqualTo(2);
            assertThat(outcome.output()).contains("nope");
        });
    }

    private void realmFile(final Path directory, final String realm) throws Exception {
        Files.createDirectories(directory);
        Files.writeString(directory.resolve("00-realm.yaml"), "realm: " + realm + "\n", StandardCharsets.UTF_8);
    }

    @Test
    void theRootOfASingleRealmIsOpenedAtStart() {
        shellContexts().run(context -> {
            realmFile(this.root, "demo");
            String name = this.root.getFileName().toString();

            Outcome outcome = launch(context, "realm show", null, null);

            assertThat(outcome.exitCode()).isZero();
            assertThat(outcome.output())
                    .startsWith("Opened the realm folder '" + name
                            + "': the root of the shell is the folder of a single realm");
            assertThat(context.getBean(ShellSession.class).openedRealm()).contains(name);
        });
    }

    @Test
    void shellRealmTakesPriorityOverTheAutomaticOpening() {
        shellContexts().run(context -> {
            realmFile(this.root, "demo");
            String name = this.root.getFileName().toString();

            Outcome outcome = launch(context, "realm show", name, null);

            assertThat(outcome.exitCode()).isZero();
            assertThat(outcome.output()).doesNotContain("Opened the realm folder");
        });
    }

    @Test
    void theDotOfShellRealmIsTheNameOfTheRootFolder() {
        shellContexts().run(context -> {
            realmFile(this.root, "demo");
            String name = this.root.getFileName().toString();

            Outcome outcome = launch(context, "realm show", ".", null);

            assertThat(outcome.exitCode()).isZero();
            assertThat(context.getBean(ShellSession.class).openedRealm()).contains(name);
        });
    }

    @Test
    void realmOpenWithTheDotNamesTheRootFolder() {
        shellContexts().run(context -> {
            realmFile(this.root, "demo");
            String name = this.root.getFileName().toString();

            Outcome outcome = launch(context, "realm open .", null, null);

            assertThat(outcome.exitCode()).isZero();
            assertThat(outcome.output()).contains("Realm '" + name + "' opened").doesNotContain("Realm '.'");
            assertThat(context.getBean(ShellSession.class).openedRealm()).contains(name);
        });
    }

    @Test
    void aRootWithoutRealmFolderOpensNothing() {
        shellContexts().run(context -> {
            Files.createDirectories(this.root.resolve("bin"));

            Outcome outcome = launch(context, "realm list", null, null);

            assertThat(outcome.exitCode()).isZero();
            assertThat(outcome.output()).contains("No realm folder under the root");
            assertThat(context.getBean(ShellSession.class).openedRealm()).isEmpty();
        });
    }

    @Test
    void aScriptDoesNotOpenTheOnlyRealmFolder() {
        shellContexts().run(context -> {
            realmFile(this.root.resolve("demo"), "demo");

            Outcome outcome = launch(context, null, null, script("realm list", "client list"));

            assertThat(outcome.exitCode()).isEqualTo(2);
            assertThat(outcome.output()).doesNotContain("Opened the realm folder");
            assertThat(context.getBean(ShellSession.class).openedRealm()).isEmpty();
        });
    }

    @Test
    void theOnlyRealmFolderIsNotOpenedByACommand() {
        shellContexts().run(context -> {
            realmFile(this.root.resolve("demo"), "demo");

            Outcome outcome = launch(context, "realm list", null, null);

            assertThat(outcome.exitCode()).isZero();
            assertThat(outcome.output()).doesNotContain("Opened the realm folder");
            assertThat(context.getBean(ShellSession.class).openedRealm()).isEmpty();
        });
    }

    @Test
    void aRootWhoseSubFolderDeclaresTheSameRealmOpens() {
        shellContexts().run(context -> {
            realmFile(this.root, "demo");
            realmFile(this.root.resolve("other"), "demo");

            Outcome outcome = launch(context, "help", null, null);

            assertThat(outcome.exitCode()).isZero();
        });
    }

    @Test
    void aRootWhoseSubFolderDeclaresAnotherRealmStopsTheLaunch() {
        shellContexts().run(context -> {
            realmFile(this.root, "demo");
            realmFile(this.root.resolve("other"), "other");

            for (String realm : new String[] {null, "."}) {
                Outcome outcome = launch(context, "help", realm, null);

                assertThat(outcome.exitCode()).isEqualTo(2);
                assertThat(outcome.output()).contains("declare different realms");
            }
        });
    }

    @Test
    void aSubFolderOfTheRootIsNotARealmFolderForShellRealm() {
        shellContexts().run(context -> {
            realmFile(this.root, "demo");
            realmFile(this.root.resolve("other"), "other");

            Outcome outcome = launch(context, "help", "other", null);

            assertThat(outcome.exitCode()).isEqualTo(2);
            assertThat(outcome.output())
                    .contains("No realm folder 'other' under the root: use 'realm list' to see the realms");
        });
    }

    @Test
    void onlyTheRealmFoldersAreListedNextToOtherFolders() {
        shellContexts().run(context -> {
            realmFile(this.root.resolve("realm"), "demo");
            Files.createDirectories(this.root.resolve("bin"));
            Files.writeString(this.root.resolve("bin/run.sh"), "echo\n", StandardCharsets.UTF_8);

            Outcome outcome = launch(context, "realm list", "realm", null);

            assertThat(outcome.exitCode()).isZero();
            assertThat(outcome.output().strip()).isEqualTo("realm");
        });
    }

    private static ShellLauncher launcher(
            final ApplicationContext context, final String command, final StringWriter output) {
        ShellProperties properties = new ShellProperties(null, null, command, null, null, null);
        return new ShellLauncher(
                properties,
                context.getBean(RuleBook.class),
                context.getBean(ReadRealms.class),
                context.getBean(ShellSession.class),
                context.getBean(CommandParser.class),
                context.getBean(CommandRegistry.class),
                context.getBean(InteractiveRunners.class),
                new PrintWriter(output, true),
                context.getBean(ConnectionCommands.class));
    }
}
