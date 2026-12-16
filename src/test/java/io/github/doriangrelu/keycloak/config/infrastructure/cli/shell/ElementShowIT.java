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
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.shell.core.autoconfigure.SpringShellAutoConfiguration;
import org.springframework.shell.core.command.CommandParser;
import org.springframework.shell.core.command.CommandRegistry;
import org.springframework.shell.test.ShellTestClient;

/** The detail of a client, a role and a group, on the realm of src/test/resources/definition/show. */
class ElementShowIT {

    private static final String ROOT = "src/test/resources/definition/show";

    private final ApplicationContextRunner contexts = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(SpringShellAutoConfiguration.class))
            .withUserConfiguration(
                    CommandLineConfiguration.class, ShellCommandConfiguration.class, ShellAdaptersConfiguration.class)
            .withPropertyValues("run.operation=SHELL", "shell.root=" + ROOT);

    private static String send(final ShellTestClient shell, final String command) throws Exception {
        return String.join("\n", shell.sendCommand(command).lines());
    }

    private static ShellTestClient opened(final AssertableApplicationContext context) throws Exception {
        ShellTestClient shell =
                new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));
        send(shell, "realm open demo");
        return shell;
    }

    @Test
    void aClientShowsItsFieldsItsOtherKeysWhoUsesItAndItsFindings() {
        this.contexts.run(context -> {
            String shown = send(opened(context), "client show shop-web");

            assertThat(shown)
                    .startsWith("shop-web  20-clients.yaml:3\n"
                            + "  Type           Single-page app (SPA)\n"
                            + "  Root URL       {{shopUrl}}\n"
                            + "  Redirect URIs  {{shopUrl}}/*\n"
                            + "  Web origins    +\n"
                            + "Other keys:\n"
                            + "  fullScopeAllowed                                          true\n"
                            + "  attributes.\"pkce.code.challenge.method\"                   S256\n"
                            + "  attributes.\"client.use.lightweight.access.token.enabled\"  true\n"
                            + "  attributes.\"client.secret\"                                (hidden)\n"
                            + "  attributes.\"custom-flag\"                                  on\n"
                            + "  protocolMappers                                           2 items (--full to show them)\n"
                            + "Used by:\n"
                            + "  group /team  clientRoles.\"shop-web\": manager  40-groups.yaml:4\n"
                            + "  user bob     clientRoles.\"{{app}}\": manager   50-users.yaml:6"
                            + " (placeholder: may cite it)\n"
                            + "Rule findings:\n"
                            + "    [advice] client.full-scope.off: ")
                    .contains("\n    Not checked (placeholders): client.redirect-uris.no-wildcard")
                    .doesNotContain("hard-coded-value");
        });
    }

    @Test
    void aClientInTwoFilesShowsBothPositions() {
        this.contexts.run(context -> {
            String shown = send(opened(context), "client show shop-api");

            assertThat(shown).startsWith("shop-api  20-clients.qua.yaml:3, 20-clients.yaml:31\n");
        });
    }

    @Test
    void fullShowsTheListsOfObjectsTheirHardCodedSecretsHidden() {
        this.contexts.run(context -> {
            String shown = send(opened(context), "client show shop-web --full");

            assertThat(shown)
                    .contains("\n  protocolMappers\n"
                            + "    - name: audience\n"
                            + "      protocol: openid-connect\n"
                            + "      protocolMapper: oidc-audience-mapper\n"
                            + "      config:\n"
                            + "        included.client.audience: shop-api\n"
                            + "        api.secret: {{shopSecret}}\n"
                            + "    - name: signer\n")
                    .contains("\n        client.secret: (hidden)")
                    .doesNotContain("hard-coded-value")
                    .doesNotContain("--full to show them");
        });
    }

    @Test
    void aClientRoleShowsItsOwnerWhoGivesItAndWhoMentionsIt() {
        this.contexts.run(context -> {
            String shown = send(opened(context), "role show manager --client shop-web");

            assertThat(shown)
                    .isEqualTo("manager  30-roles.yaml:5\n"
                            + "  Owner        client shop-web\n"
                            + "  Description  Manages the shop\n"
                            + "Used by:\n"
                            + "  group /team      clientRoles.\"shop-web\": manager"
                            + "                           40-groups.yaml:4\n"
                            + "  user bob         clientRoles.\"{{app}}\": manager"
                            + "                            50-users.yaml:6 (placeholder: may cite it)\n"
                            + "  client shop-api  authorizationSettings.policies.config.roles  mentions it"
                            + "  20-clients.yaml:31");
        });
    }

    @Test
    void aGroupShowsItsRolesItsSubGroupsAndItsUsers() {
        this.contexts.run(context -> {
            String shown = send(opened(context), "group show /team");

            assertThat(shown)
                    .isEqualTo("/team  40-groups.yaml:4\n"
                            + "  Path          /team\n"
                            + "  Client roles  shop-web/manager\n"
                            + "  Sub-groups    /team/leads\n"
                            + "Used by:\n"
                            + "  user alice  groups: /team  50-users.yaml:3");
        });
    }

    /** What a script command gave: the exit code and what it printed. */
    private record Outcome(int exitCode, String output) {}

    private static Outcome script(final AssertableApplicationContext context, final String command) {
        StringWriter output = new StringWriter();
        ShellLauncher launcher = new ShellLauncher(
                new ShellProperties(Path.of(ROOT), null, command, "demo", null, null),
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

    @Test
    void inAScriptAnUnknownElementGivesCode2() {
        this.contexts.run(context -> {
            Outcome client = script(context, "client show nope");
            assertThat(client.exitCode()).isEqualTo(2);
            assertThat(client.output()).contains("Client 'nope' does not exist");

            assertThat(script(context, "role show nope").exitCode()).isEqualTo(2);
            assertThat(script(context, "group show /nope").exitCode()).isEqualTo(2);
        });
    }

    @Test
    void inAScriptAKnownElementGivesCode0() {
        this.contexts.run(context -> {
            Outcome outcome = script(context, "client show shop-web");

            assertThat(outcome.exitCode()).isZero();
            assertThat(outcome.output()).contains("shop-web  20-clients.yaml:3");
        });
    }

    @Test
    void aColouredSessionPaintsTheTitles() {
        ShellStyle style = ShellStyle.of(true, false, StandardCharsets.UTF_8);
        this.contexts.run(context -> {
            context.getBean(ShellSession.class).useStyle(style);
            String shown = send(opened(context), "client show shop-web");

            assertThat(shown)
                    .contains(style.paint(Tone.NAME, "shop-web"))
                    .contains(style.paint(Tone.TITLE, "Other keys:"))
                    .contains(style.paint(Tone.TITLE, "Used by:"))
                    .contains(style.paint(Tone.TITLE, "Rule findings:"));
        });
    }
}
