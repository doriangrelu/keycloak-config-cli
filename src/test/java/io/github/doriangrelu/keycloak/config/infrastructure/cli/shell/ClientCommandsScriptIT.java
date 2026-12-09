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

/**
 * The client commands in script mode ({@code shell.command}): the real reader answers nothing, so every question
 * takes its proposal, and fails only when it has none.
 */
class ClientCommandsScriptIT {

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

    /** What a script command gave: the exit code and what it printed. */
    private record Outcome(int exitCode, String output) {}

    private static Outcome script(final AssertableApplicationContext context, final String command) {
        StringWriter output = new StringWriter();
        ShellLauncher launcher = new ShellLauncher(
                new ShellProperties(null, null, command, null, null, null),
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

    private static void realm(final AssertableApplicationContext context) {
        assertThat(script(context, "realm create --folder demo --realm demo --format yaml")
                        .exitCode())
                .isZero();
    }

    private String clients() throws Exception {
        return Files.readString(this.root.resolve("demo/20-clients.yaml"), StandardCharsets.UTF_8);
    }

    @Test
    void theUrlGivesTheUrisAndNoNameIsNeeded() {
        contexts().run(context -> {
            realm(context);

            Outcome outcome =
                    script(context, "client create --id frontend --type spa --url \"{{appUrl}}\" --declare-type");

            assertThat(outcome.exitCode()).isZero();
            assertThat(clients())
                    .contains("{{appUrl}}/*")
                    .contains("\"{{appUrl}}\"")
                    .doesNotContain("name:")
                    .doesNotContain("description:");
        });
    }

    @Test
    void theUrlGivesTheRootUrlTheBaseUrlAndThePostLogoutRedirectUris() {
        contexts().run(context -> {
            realm(context);

            Outcome outcome =
                    script(context, "client create --id shop --type spa --url https://shop.example.org --declare-type");

            assertThat(outcome.exitCode()).isZero();
            assertThat(clients())
                    .contains("rootUrl: https://shop.example.org")
                    .contains("baseUrl: /")
                    .contains("post.logout.redirect.uris: https://shop.example.org/*");
        });
    }

    @Test
    void withoutUrlNorUrisAScriptFailsWithoutWriting() {
        contexts().run(context -> {
            realm(context);

            Outcome outcome = script(context, "client create --id shop --type spa --declare-type");

            assertThat(outcome.exitCode()).isEqualTo(2);
            assertThat(outcome.output()).contains("Application URL");
            assertThat(this.root.resolve("demo/20-clients.yaml")).doesNotExist();
        });
    }

    @Test
    void theUrlOptionsOfCreateReplaceTheProposedValues() {
        contexts().run(context -> {
            realm(context);

            Outcome outcome = script(
                    context,
                    "client create --id shop --type spa --url https://shop.example.org"
                            + " --root-url https://root.example.org --post-logout-redirect-uris none --declare-type");

            assertThat(outcome.exitCode()).isZero();
            assertThat(clients()).contains("rootUrl: https://root.example.org").doesNotContain("post.logout");
        });
    }

    @Test
    void theUrlOptionsOfEditAreWritten() {
        contexts().run(context -> {
            realm(context);
            script(
                    context,
                    "client create --id shop --type web-application --url https://shop.example.org --secret none"
                            + " --declare-type");

            Outcome outcome = script(
                    context,
                    "client edit shop --root-url https://new.example.org --base-url /home"
                            + " --post-logout-redirect-uris \"https://new.example.org/bye, https://new.example.org/*\""
                            + " --frontchannel-logout-url https://new.example.org/logout"
                            + " --backchannel-logout-url https://new.example.org/backchannel"
                            + " --admin-url https://new.example.org/admin");

            assertThat(outcome.exitCode()).isZero();
            assertThat(clients())
                    .contains("rootUrl: https://new.example.org")
                    .contains("baseUrl: /home")
                    .contains("adminUrl: https://new.example.org/admin")
                    .contains("frontchannelLogout: true")
                    .contains("https://new.example.org/bye##https://new.example.org/*")
                    .contains("frontchannel.logout.url: https://new.example.org/logout")
                    .contains("backchannel.logout.url: https://new.example.org/backchannel");
        });
    }

    @Test
    void editingTheDescriptionChangesOnlyTheDescription() {
        contexts().run(context -> {
            realm(context);
            script(context, "client create --id frontend --name Front --type spa --url \"{{appUrl}}\" --declare-type");

            Outcome outcome = script(context, "client edit frontend --description after");

            assertThat(outcome.exitCode()).isZero();
            assertThat(clients()).contains("after").contains("Front").contains("{{appUrl}}/*");
        });
    }

    @Test
    void theFirstClientWithoutDeclareTypeFails() {
        contexts().run(context -> {
            realm(context);

            Outcome outcome = script(context, "client create --id frontend --type spa --url https://a");

            assertThat(outcome.exitCode()).isEqualTo(2);
            assertThat(outcome.output()).contains("--declare-type");
            assertThat(this.root.resolve("demo/20-clients.yaml")).doesNotExist();
        });
    }

    @Test
    void aMissingTypeFailsWithoutWriting() {
        contexts().run(context -> {
            realm(context);

            Outcome outcome = script(context, "client create --id frontend --declare-type");

            assertThat(outcome.exitCode()).isEqualTo(2);
            assertThat(outcome.output()).contains("Application type");
            assertThat(this.root.resolve("demo/20-clients.yaml")).doesNotExist();
        });
    }

    @Test
    void aSecretWithADefaultFails() {
        contexts().run(context -> {
            realm(context);

            Outcome outcome = script(
                    context, "client create --id svc --type service --secret \"{{svcSecret:s3cr3t}}\" --declare-type");

            assertThat(outcome.exitCode()).isEqualTo(2);
            assertThat(this.root.resolve("demo/20-clients.yaml")).doesNotExist();
        });
    }
}
