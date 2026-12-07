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
import static org.springframework.shell.test.ShellInputProvider.providerFor;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.doriangrelu.keycloak.config.application.common.ApplicationException;
import io.github.doriangrelu.keycloak.config.application.definition.InvalidRealmFolderException;
import io.github.doriangrelu.keycloak.config.application.definition.RealmFolderExistsException;
import io.github.doriangrelu.keycloak.config.application.definition.SingleRealmFolderException;
import io.github.doriangrelu.keycloak.config.domain.definition.InvalidTemplatedValueException;
import io.github.doriangrelu.keycloak.config.infrastructure.cli.CommandLineConfiguration;
import io.github.doriangrelu.keycloak.config.infrastructure.cli.ShellAdaptersConfiguration;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.shell.core.autoconfigure.SpringShellAutoConfiguration;
import org.springframework.shell.core.command.CommandParser;
import org.springframework.shell.core.command.CommandRegistry;
import org.springframework.shell.test.ShellTestClient;

/** The realm create command, on an empty root. */
class RealmCreateIT {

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

    @Test
    void createsTheRealmFromItsOptionsAndOpensIt() {
        contexts().run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

            assertThat(String.join(
                            "\n",
                            shell.sendCommand("realm create --folder demo --realm \"{{env}}-demo\" --format json")
                                    .lines()))
                    .contains("Realm 'demo' created: demo/00-realm.json");
            assertThat(this.root.resolve("demo/00-realm.json")).exists();
            assertThat(String.join("\n", shell.sendCommand("realm show").lines()))
                    .contains("Clients:");
        });
    }

    @Test
    void asksForWhatTheOptionsDoNotGive() {
        contexts().run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

            shell.sendCommand(
                    providerFor("realm create").withInput("demo2", "", "1").build());

            assertThat(Files.readString(this.root.resolve("demo2/00-realm.yaml"), StandardCharsets.UTF_8))
                    .contains("realm: demo2");
        });
    }

    @Test
    void anInvalidPlaceholderInTheRealmOptionFailsTheCommand() {
        contexts().run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

            assertThatThrownBy(() -> shell.sendCommand("realm create --folder demo --realm \"{{oops\" --format yaml"))
                    .hasRootCauseInstanceOf(InvalidTemplatedValueException.class);
            assertThat(this.root.resolve("demo")).doesNotExist();
        });
    }

    @Test
    void anUnknownFormatFailsTheCommandNamingTheAcceptedOnes() {
        contexts().run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

            assertThatThrownBy(() -> shell.sendCommand("realm create --folder demo --realm demo --format xml"))
                    .hasRootCauseMessage("Unknown format 'xml': use yaml or json")
                    .hasRootCauseInstanceOf(ApplicationException.class);
        });
    }

    @Test
    void anInvalidFolderFailsTheCommand() {
        contexts().run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

            assertThatThrownBy(() -> shell.sendCommand("realm create --folder ../x --realm x --format yaml"))
                    .hasRootCauseInstanceOf(InvalidRealmFolderException.class);
        });
    }

    @Test
    void anInvalidFolderOptionFailsBeforeTheOtherQuestionsAndWritesNothing() {
        contexts().run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

            assertThatThrownBy(() -> shell.sendCommand("realm create --folder \"my realm\""))
                    .hasRootCauseInstanceOf(InvalidRealmFolderException.class);
            assertThat(this.root).isEmptyDirectory();
        });
    }

    @Test
    void anExistingFolderOptionFailsBeforeTheOtherQuestionsAndWritesNothing() throws Exception {
        Files.createDirectory(this.root.resolve("demo"));
        contexts().run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

            assertThatThrownBy(() -> shell.sendCommand("realm create --folder DEMO"))
                    .hasRootCauseInstanceOf(RealmFolderExistsException.class);
            assertThat(this.root.resolve("demo")).isEmptyDirectory();
        });
    }

    @Test
    void aFolderThatHoldsNoRealmFileIsRefusedToo() throws Exception {
        Files.createDirectory(this.root.resolve("bin"));
        Files.writeString(this.root.resolve("bin/tool.txt"), "x\n", StandardCharsets.UTF_8);
        contexts().run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

            assertThatThrownBy(() -> shell.sendCommand("realm create --folder bin"))
                    .hasRootCauseInstanceOf(RealmFolderExistsException.class);
            try (var written = Files.list(this.root.resolve("bin"))) {
                assertThat(written.map(file -> file.getFileName().toString())).containsExactly("tool.txt");
            }
        });
    }

    @Test
    void theRootOfASingleRealmIsRefusedBeforeAnyQuestion() throws Exception {
        Files.writeString(this.root.resolve("00-realm.yaml"), "realm: solo\n", StandardCharsets.UTF_8);
        contexts().run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

            // No input is given: a question would fail on the missing answer, not with this exception
            assertThatThrownBy(() -> shell.sendCommand("realm create"))
                    .hasRootCauseInstanceOf(SingleRealmFolderException.class);
            try (var written = Files.list(this.root)) {
                assertThat(written.count()).isEqualTo(1);
            }
        });
    }

    @Test
    void anInvalidOrExistingFolderAnswerIsAskedAgain() throws Exception {
        Files.createDirectory(this.root.resolve("demo"));
        contexts().run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

            var screen = shell.sendCommand(providerFor("realm create")
                    .withInput("my realm", "Demo", "{{x", "demo3", "", "1")
                    .build());

            assertThat(String.join("\n", screen.lines()))
                    .contains("Invalid realm folder 'my realm'")
                    .contains("already exists");
            assertThat(this.root.resolve("demo3/00-realm.yaml")).exists();
        });
    }

    private ApplicationContextRunner contextsWithRealmDefaults() {
        return contexts().withPropertyValues("shell.rules=src/test/resources/rules/realm-defaults.yaml");
    }

    @Test
    void realmCreateWritesTypedDefaultsInYaml() {
        contextsWithRealmDefaults().run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

            shell.sendCommand("realm create --folder typed --realm typed --format yaml");

            String file = Files.readString(this.root.resolve("typed/00-realm.yaml"), StandardCharsets.UTF_8);
            assertThat(file)
                    .containsPattern("(?m)^bruteForceProtected: true$")
                    .containsPattern("(?m)^failureFactor: 5$")
                    .containsPattern("(?m)^passwordPolicy: ['\"]?length\\(12\\) and notUsername\\(undefined\\)['\"]?$")
                    .containsPattern("(?s)defaultOptionalClientScopes:\\s*\\R\\s*- address\\s*\\R\\s*- phone");
        });
    }

    @Test
    void realmCreateWritesTypedDefaultsInJson() {
        contextsWithRealmDefaults().run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

            shell.sendCommand("realm create --folder typedjson --realm typedjson --format json");

            JsonNode json = new ObjectMapper()
                    .readTree(this.root.resolve("typedjson/00-realm.json").toFile());
            assertThat(json.get("bruteForceProtected").isBoolean()).isTrue();
            assertThat(json.get("bruteForceProtected").booleanValue()).isTrue();
            assertThat(json.get("failureFactor").isIntegralNumber()).isTrue();
            assertThat(json.get("failureFactor").intValue()).isEqualTo(5);
            assertThat(json.get("passwordPolicy").textValue()).isEqualTo("length(12) and notUsername(undefined)");
            assertThat(json.get("defaultOptionalClientScopes").isArray()).isTrue();
            assertThat(json.get("defaultOptionalClientScopes").get(0).textValue())
                    .isEqualTo("address");
            assertThat(json.get("defaultOptionalClientScopes").get(1).textValue())
                    .isEqualTo("phone");
        });
    }

    @Test
    void aCreatedRealmWritesItsHardenedDefaultRole() {
        contexts().run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

            shell.sendCommand("realm create --folder shop --realm Shop --format yaml");

            String roles = Files.readString(this.root.resolve("shop/30-roles.yaml"), StandardCharsets.UTF_8);
            assertThat(roles)
                    .contains("name: default-roles-shop")
                    .contains("description: ${role_default-roles}")
                    .containsPattern("(?m)^\\s*realm: \\[\\]$")
                    .containsPattern("(?s)account:\\s*\\R\\s*- view-profile\\s*\\R\\s*- manage-account");
        });
    }

    @Test
    void aCreatedRealmWritesItsHardenedDefaultRoleInJson() {
        contexts().run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

            shell.sendCommand("realm create --folder shopjson --realm Shop --format json");

            JsonNode role = new ObjectMapper()
                    .readTree(this.root.resolve("shopjson/30-roles.json").toFile())
                    .get("roles")
                    .get("realm")
                    .get(0);
            assertThat(role.get("name").textValue()).isEqualTo("default-roles-shop");
            assertThat(role.get("composites").get("realm").isArray()).isTrue();
            assertThat(role.get("composites").get("realm")).isEmpty();
            assertThat(role.get("composites").get("client").get("account"))
                    .extracting(JsonNode::textValue)
                    .containsExactly("view-profile", "manage-account");
        });
    }

    @Test
    void noRolesFileWhenTheDefaultRoleRuleIsDisabled() {
        contexts()
                .withPropertyValues("shell.rules=src/test/resources/rules/disable-default-roles.yaml")
                .run(context -> {
                    ShellTestClient shell = new ShellTestClient(
                            context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

                    shell.sendCommand("realm create --folder shop --realm Shop --format yaml");

                    assertThat(this.root.resolve("shop/00-realm.yaml")).exists();
                    assertThat(this.root.resolve("shop/30-roles.yaml")).doesNotExist();
                });
    }

    @Test
    void noRolesFileForATemplatedRealmName() {
        contexts().run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

            shell.sendCommand("realm create --folder tpl --realm \"{{env}}-shop\" --format yaml");

            assertThat(this.root.resolve("tpl/30-roles.yaml")).doesNotExist();
        });
    }

    @Test
    void theHardenedDefaultRoleOfACreatedRealmRaisesNoFindingOnReopening() {
        contexts().run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

            shell.sendCommand("realm create --folder shop --realm Shop --format yaml");
            String shown =
                    String.join("\n", shell.sendCommand("realm open shop").lines())
                            + String.join("\n", shell.sendCommand("realm show").lines());

            assertThat(shown)
                    .doesNotContain("realm.default-roles.no-offline-access")
                    .doesNotContain("group.defined-roles")
                    .doesNotContain("role.unique-identifier");
        });
    }

    @Test
    void realmCreateSaysTheRealmRolesAreDeclared() {
        contexts().run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

            String output = String.join(
                    "\n",
                    shell.sendCommand("realm create --folder shop --realm Shop --format yaml")
                            .lines());

            assertThat(output)
                    .contains("The realm roles are declared in 30-roles.yaml:"
                            + " an import deletes the realm roles the files do not declare.");
        });
    }

    @Test
    void realmCreateDoesNotMentionDeclaredRolesWhenNoRoleIsWritten() {
        contexts().run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

            String output = String.join(
                    "\n",
                    shell.sendCommand("realm create --folder tpl --realm \"{{env}}-shop\" --format yaml")
                            .lines());

            assertThat(output).doesNotContain("realm roles are declared");
        });
    }

    @Test
    void aRealmRoleIsCreatedOnAFreshRealmWithoutDeclareTypeNorWarning() {
        contexts().run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));
            shell.sendCommand("realm create --folder shop --realm Shop --format yaml");

            String output = String.join(
                    "\n",
                    shell.sendCommand("role create --name admin --description d")
                            .lines());

            assertThat(output).contains("✔ Role 'admin' written to shop/30-roles.yaml");
            assertThat(output).doesNotContain("--declare-type").doesNotContain("will be deleted");
        });
    }

    @Test
    void openingARealmWhoseDefaultRoleHoldsOfflineAccessShowsTheFinding() throws Exception {
        Files.createDirectory(this.root.resolve("shop"));
        Files.writeString(this.root.resolve("shop/00-realm.yaml"), "realm: Shop\nenabled: true\n");
        Files.writeString(this.root.resolve("shop/30-roles.yaml"), """
                realm: Shop
                roles:
                  realm:
                    - name: default-roles-shop
                      description: ${role_default-roles}
                      composites:
                        realm:
                          - offline_access
                """);
        contexts().run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));

            String output =
                    String.join("\n", shell.sendCommand("realm open shop").lines())
                            + String.join("\n", shell.sendCommand("realm show").lines());

            assertThat(output).contains("realm.default-roles.no-offline-access");
        });
    }
}
