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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.doriangrelu.keycloak.config.application.definition.NoRealmOpenedException;
import io.github.doriangrelu.keycloak.config.infrastructure.cli.CommandLineConfiguration;
import io.github.doriangrelu.keycloak.config.infrastructure.cli.ShellAdaptersConfiguration;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.shell.core.autoconfigure.SpringShellAutoConfiguration;
import org.springframework.shell.core.command.CommandParser;
import org.springframework.shell.core.command.CommandRegistry;
import org.springframework.shell.test.ShellTestClient;

/** The realm commands, on the folders of src/test/resources/definition/realms. */
class RealmCommandsIT {

    private final ApplicationContextRunner contexts = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(SpringShellAutoConfiguration.class))
            .withUserConfiguration(
                    CommandLineConfiguration.class, ShellCommandConfiguration.class, ShellAdaptersConfiguration.class)
            .withPropertyValues("run.operation=SHELL", "shell.root=src/test/resources/definition/realms");

    @Test
    void listOpenShow() {
        this.contexts.run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

            assertThat(String.join("\n", shell.sendCommand("realm list").lines()))
                    .contains("split")
                    .contains("broken");
            assertThat(String.join("\n", shell.sendCommand("realm open split").lines()))
                    .contains("✔ Realm 'split' opened (3 clients, 2 roles, 2 groups)");
            assertThat(String.join("\n", shell.sendCommand("realm show").lines()))
                    .contains("frontend")
                    .contains("SPA")
                    .contains("20-clients.yaml:3")
                    .contains("/team/devs");
        });
    }

    @Test
    void aReadOnlyRealmSaysWhichFileToFix() {
        this.contexts.run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

            assertThat(String.join("\n", shell.sendCommand("realm open broken").lines()))
                    .contains("00-realm.yaml:2")
                    .contains("read-only");
        });
    }

    /**
     * The session of Spring Shell and the script mode of {@link ShellLauncher} print the message of the cause; the test
     * client of Spring Shell throws the failure instead.
     */
    @Test
    void showWithoutAnOpenedRealmExplainsWhatToDo() {
        this.contexts.run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

            assertThatThrownBy(() -> shell.sendCommand("realm show"))
                    .hasRootCauseInstanceOf(NoRealmOpenedException.class)
                    .hasRootCauseMessage("No realm opened: use 'realm open <folder>'");
        });
    }

    @Test
    void openingARealmShowsItsFindings() {
        this.contexts
                .withPropertyValues("shell.root=src/test/resources/definition/findings")
                .run(context -> {
                    ShellTestClient shell = new ShellTestClient(
                            context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

                    assertThat(String.join(
                                    "\n",
                                    shell.sendCommand("realm open wildcard").lines()))
                            .contains("Rule findings:")
                            .contains("  20-clients.yaml:2 open-door")
                            .contains("    [required] client.redirect-uris.no-wildcard: ");
                });
    }

    @Test
    void openingARealmWithoutFindingsShowsNone() {
        this.contexts
                .withPropertyValues("shell.root=src/test/resources/definition/findings")
                .run(context -> {
                    ShellTestClient shell = new ShellTestClient(
                            context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

                    assertThat(String.join(
                                    "\n", shell.sendCommand("realm open clean").lines()))
                            .doesNotContain("Rule findings:")
                            .doesNotContain("Disabled rules:");
                });
    }

    @Test
    void openingARealmShowsTheDisabledRules() {
        this.contexts
                .withPropertyValues("shell.rules=src/test/resources/rules/disable-pkce.yaml")
                .run(context -> {
                    ShellTestClient shell = new ShellTestClient(
                            context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

                    assertThat(String.join(
                                    "\n", shell.sendCommand("realm open split").lines()))
                            .contains("Disabled rules:")
                            .contains("  client.spa.pkce (legacy-portal): Legacy portal without PKCE support.");
                });
    }

    @Test
    void aReadOnlyRealmStillOpensAndShowsWhatCanBeChecked() {
        this.contexts.run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

            assertThat(String.join("\n", shell.sendCommand("realm open broken").lines()))
                    .contains("✔ Realm 'broken' opened")
                    .contains("read-only");
        });
    }

    @Test
    void aColouredSessionPaintsTheListsAndTheShow() {
        ShellStyle style = ShellStyle.of(true, false, StandardCharsets.UTF_8);
        this.contexts.run(context -> {
            context.getBean(ShellSession.class).useStyle(style);
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

            assertThat(String.join("\n", shell.sendCommand("realm list").lines()))
                    .contains(style.paint(Tone.NAME, "split"));
            assertThat(String.join("\n", shell.sendCommand("realm open split").lines()))
                    .contains(style.paint(Tone.SUCCESS, "✔ Realm '")
                            + style.paint(Tone.NAME, "split")
                            + style.paint(Tone.SUCCESS, "' opened (3 clients, 2 roles, 2 groups)"));
            String shown = String.join("\n", shell.sendCommand("realm show").lines());
            assertThat(shown)
                    .contains(style.paint(Tone.TITLE, "Clients:"))
                    .contains(style.paint(Tone.TITLE, "Roles:"))
                    .contains(style.paint(Tone.TITLE, "Groups:"))
                    .contains(style.paint(Tone.NAME, "frontend"))
                    .contains(style.paint(Tone.MUTED, " (SPA) — 20-clients.yaml:3"))
                    .contains(style.paint(Tone.NAME, "/team/devs"));
        });
    }

    @Test
    void aColouredSessionPaintsTheFindingsAndTheDisabledRules() {
        ShellStyle style = ShellStyle.of(true, false, StandardCharsets.UTF_8);
        this.contexts
                .withPropertyValues("shell.root=src/test/resources/definition/findings")
                .run(context -> {
                    context.getBean(ShellSession.class).useStyle(style);
                    ShellTestClient shell = new ShellTestClient(
                            context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

                    String opened = String.join(
                            "\n", shell.sendCommand("realm open wildcard").lines());

                    assertThat(opened)
                            .contains(style.paint(Tone.TITLE, "Rule findings:"))
                            .contains("  " + style.paint(Tone.MUTED, "20-clients.yaml:2") + " "
                                    + style.paint(Tone.NAME, "open-door"))
                            .contains("\u001b[31m    [required] client.redirect-uris.no-wildcard: ");
                });
        this.contexts
                .withPropertyValues("shell.rules=src/test/resources/rules/disable-pkce.yaml")
                .run(context -> {
                    context.getBean(ShellSession.class).useStyle(style);
                    ShellTestClient shell = new ShellTestClient(
                            context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

                    assertThat(String.join(
                                    "\n", shell.sendCommand("realm open split").lines()))
                            .contains(style.paint(Tone.TITLE, "Disabled rules:"))
                            .contains("  " + style.paint(Tone.NAME, "client.spa.pkce")
                                    + style.paint(Tone.MUTED, " (legacy-portal): Legacy portal without PKCE support."));
                });
    }

    @Test
    void theUncheckedRulesSitAtTheSameIndentAsInClientShow() {
        this.contexts
                .withPropertyValues("shell.root=src/test/resources/definition/settings")
                .run(context -> {
                    ShellTestClient shell = new ShellTestClient(
                            context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));
                    shell.sendCommand("realm open pending");
                    String text =
                            String.join("\n", shell.sendCommand("realm show").lines());

                    assertThat(text)
                            .contains("\n    Not checked (placeholders): realm.ssl-required")
                            .doesNotContain("\n      Not checked");
                });
    }

    private static String shown(final AssertableApplicationContext context, final String command) throws Exception {
        ShellTestClient shell =
                new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));
        shell.sendCommand("realm open demo");
        return String.join("\n", shell.sendCommand(command).lines());
    }

    @Test
    void showListsTheSettingsOfTheRealmAfterTheGroups() {
        this.contexts
                .withPropertyValues("shell.root=src/test/resources/definition/settings")
                .run(context -> {
                    String text = shown(context, "realm show");

                    assertThat(text.indexOf("Groups:")).isLessThan(text.indexOf("Settings:"));
                    assertThat(text)
                            .contains("Settings:")
                            .containsPattern("displayName\\s+Shop")
                            .containsPattern("smtpServer\\.password\\s+\\(hidden\\)")
                            .containsPattern("smtpServer\\.user\\s+noreply")
                            .containsPattern("clientScopes\\s+2 items \\(--full to show them\\)")
                            .containsPattern("defaultDefaultClientScopes\\s+\\[\\]")
                            .doesNotContain("not-a-real-secret")
                            .doesNotContainPattern("\\n  clients\\s")
                            .contains("Rule findings:")
                            .contains("[required] realm.brute-force");
                });
    }

    @Test
    void aSettingWrittenDifferentlyInTwoFilesShowsOneLinePerValueWithItsFile() {
        this.contexts
                .withPropertyValues("shell.root=src/test/resources/definition/settings")
                .run(context -> {
                    String text = shown(context, "realm show");

                    assertThat(text)
                            .containsPattern("sslRequired\\s+external\\s+\\(00-realm\\.yaml\\)")
                            .containsPattern("sslRequired\\s+none\\s+\\(00-realm\\.qua\\.yaml\\)")
                            .doesNotContainPattern("displayName\\s+Shop\\s+\\(");
                });
    }

    @Test
    void fullShowsTheListsOfObjectsWithTheirSecretsHidden() {
        this.contexts
                .withPropertyValues("shell.root=src/test/resources/definition/settings")
                .run(context -> {
                    String text = shown(context, "realm show --full");

                    assertThat(text)
                            .contains("name: profile")
                            .contains("name: email")
                            .contains("secret: (hidden)")
                            .contains("claim.name: team")
                            .doesNotContain("not-a-real-secret")
                            .doesNotContain("items (--full");
                });
    }

    @Test
    void fullShowHidesTheCredentialsOfUsersAndComponents() {
        this.contexts
                .withPropertyValues("shell.root=src/test/resources/definition/settings")
                .run(context -> {
                    ShellTestClient shell = new ShellTestClient(
                            context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));
                    shell.sendCommand("realm open pending");
                    String text = String.join(
                            "\n", shell.sendCommand("realm show --full").lines());

                    assertThat(text)
                            .doesNotContain("hard-coded-user-password")
                            .doesNotContain("hard-coded-bind-credential")
                            .contains("value: (hidden)")
                            .containsPattern("bindCredential:\\s+- \\(hidden\\)");
                });
    }
}
