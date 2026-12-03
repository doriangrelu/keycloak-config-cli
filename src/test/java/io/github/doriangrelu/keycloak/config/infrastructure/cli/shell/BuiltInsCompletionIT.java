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

import io.github.doriangrelu.keycloak.config.application.definition.ClientSecrets;
import io.github.doriangrelu.keycloak.config.application.definition.Connection;
import io.github.doriangrelu.keycloak.config.application.definition.ExtractedRealm;
import io.github.doriangrelu.keycloak.config.application.definition.KeycloakUnreachableException;
import io.github.doriangrelu.keycloak.config.application.definition.ReadRealms;
import io.github.doriangrelu.keycloak.config.application.definition.RealmSnapshot;
import io.github.doriangrelu.keycloak.config.application.definition.RuleBook;
import io.github.doriangrelu.keycloak.config.application.definition.port.KeycloakConnector;
import io.github.doriangrelu.keycloak.config.application.importation.ImportFile;
import io.github.doriangrelu.keycloak.config.application.importation.ImportReport;
import io.github.doriangrelu.keycloak.config.application.reconcile.PlannedChange;
import io.github.doriangrelu.keycloak.config.domain.definition.Target;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.BuiltIns;
import io.github.doriangrelu.keycloak.config.domain.reconcile.ResourceType;
import io.github.doriangrelu.keycloak.config.infrastructure.cli.CommandLineConfiguration;
import io.github.doriangrelu.keycloak.config.infrastructure.cli.ShellAdaptersConfiguration;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.shell.core.ShellRunner;
import org.springframework.shell.core.autoconfigure.SpringShellAutoConfiguration;
import org.springframework.shell.core.command.CommandParser;
import org.springframework.shell.core.command.CommandRegistry;
import org.springframework.shell.test.ShellTestClient;

/**
 * Connected to a target, the shell takes the roles and clients Keycloak creates from the opened realm on the target,
 * not from the reference realm: the choices of {@code group create}, the {@code group.defined-roles} rule and the
 * clients {@code role create} leaves out (a double of the connection; see {@code BuiltInsKeycloakIT} for a real
 * Keycloak).
 */
@Timeout(value = 60, unit = TimeUnit.SECONDS)
class BuiltInsCompletionIT {

    /** A realm role and a client role Keycloak created on the target, which the reference realm does not have. */
    private static final String TARGET_ROLE = "keycloak-new-role";

    private static final String TARGET_CLIENT_ROLE = "realm-management/manage-workflows";
    private static final String TARGET_CLIENT = "keycloak-new-client";
    private static final String WARNING =
            "Keycloak built-in roles and clients read from the reference realm: Keycloak unreachable";
    private static final String RULE = "group.defined-roles";

    @TempDir
    Path root;

    private final Map<String, String> environment = new HashMap<>();
    /** The realms whose built-ins the double was asked. */
    private final List<String> reads = new ArrayList<>();

    private boolean unreachable;

    private final KeycloakConnector connector = (target, secret) -> new FakeConnection(target);

    @BeforeEach
    void writeTheTargets() throws IOException {
        Files.writeString(
                this.root.resolve("kcc-targets.yaml"),
                "targets:\n  local:\n    url: http://local.test:8080\n    user: admin\n",
                StandardCharsets.UTF_8);
        this.environment.put("KCC_LOCAL_PASSWORD", "local-password");
    }

    private ApplicationContextRunner contexts() {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(SpringShellAutoConfiguration.class))
                .withUserConfiguration(
                        CommandLineConfiguration.class,
                        ShellCommandConfiguration.class,
                        ShellAdaptersConfiguration.class)
                .withBean(EnvironmentVariables.class, () -> this.environment::get)
                .withBean(
                        "fakeKeycloakConnector",
                        KeycloakConnector.class,
                        () -> this.connector,
                        definition -> definition.setPrimary(true))
                .withPropertyValues(
                        "run.operation=SHELL",
                        "shell.root=" + this.root.toString().replace('\\', '/'));
    }

    /** What a launch gave: the exit code and what it printed. */
    private record Outcome(int exitCode, String output) {}

    /** Creates the realm {@code demo} with a group, then runs the lines on it, in a script. */
    private Outcome script(final ApplicationContext context, final String... lines) throws IOException {
        if (!Files.exists(this.root.resolve("demo"))) {
            Outcome created = launch(
                    context,
                    new ShellProperties(
                            this.root,
                            null,
                            "realm create --folder demo --realm demo --format yaml",
                            null,
                            null,
                            null));
            assertThat(created.exitCode()).as(created.output()).isZero();
        }
        Path file = this.root.resolve("session.kcc");
        Files.writeString(file, String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
        return launch(context, new ShellProperties(this.root, null, null, "demo", file, null));
    }

    private static Outcome launch(final ApplicationContext context, final ShellProperties properties) {
        StringWriter output = new StringWriter();
        ShellLauncher launcher = new ShellLauncher(
                properties,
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

    private static ShellTestClient shellOf(final ApplicationContext context) throws Exception {
        ShellTestClient shell =
                new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));
        shell.sendCommand("realm create --folder demo --realm demo --format yaml");
        return shell;
    }

    /** The choices {@code group create} offers, none chosen. */
    private static String offeredRoles(final ShellTestClient shell) throws Exception {
        return String.join(
                "\n",
                shell.sendCommand(providerFor("group create --name team --declare-type")
                                .withInput("")
                                .build())
                        .lines());
    }

    private String groups() throws IOException {
        return Files.readString(this.root.resolve("demo/40-groups.yaml"), StandardCharsets.UTF_8);
    }

    @Test
    void groupCreateOffersTheTargetKeycloakRoles() {
        contexts().run(context -> {
            ShellTestClient shell = shellOf(context);
            shell.sendCommand("connect local");

            String offered = offeredRoles(shell);

            assertThat(offered)
                    .contains(TARGET_ROLE + " — realm (Keycloak)")
                    .contains(TARGET_CLIENT_ROLE + " — client realm-management (Keycloak)")
                    .contains("default-roles-demo — realm")
                    .doesNotContain("default-roles-demo — realm (Keycloak)")
                    .contains("offline_access — realm (Keycloak)")
                    .doesNotContain("realm_name_placeholder")
                    .doesNotContain("reference realm");
            assertThat(this.reads).containsExactly("demo");
        });
    }

    @Test
    void aHandMadeRoleOfTheTargetIsNotOffered() {
        contexts().run(context -> {
            ShellTestClient shell = shellOf(context);
            shell.sendCommand("connect local");

            assertThat(offeredRoles(shell)).doesNotContain("manager").doesNotContain("shop");
        });
    }

    @Test
    void theRuleAcceptsATargetKeycloakRole() {
        contexts().run(context -> {
            Outcome offline = script(
                    context,
                    "group create --name team --realm-roles " + TARGET_ROLE + " --client-roles none --declare-type");
            Outcome connected = script(
                    context,
                    "connect local",
                    "group create --name team --realm-roles " + TARGET_ROLE + " --client-roles " + TARGET_CLIENT_ROLE
                            + " --declare-type",
                    "realm open demo");

            assertThat(offline.exitCode()).isEqualTo(2);
            assertThat(offline.output()).contains("Role '" + TARGET_ROLE + "' is neither defined");
            assertThat(connected.exitCode()).as(connected.output()).isZero();
            assertThat(connected.output()).contains("Group '/team' written").doesNotContain(RULE);
            assertThat(groups()).contains(TARGET_ROLE).contains("manage-workflows");

            Outcome reopened = script(context, "realm open demo");
            assertThat(reopened.output()).contains("[required] " + RULE);
        });
    }

    @Test
    void roleCreateDoesNotOfferKeycloakClients() {
        contexts().run(context -> {
            ShellTestClient shell = shellOf(context);
            shell.sendCommand("client create --id shop --type spa --url https://shop.example.org --declare-type");
            shell.sendCommand(
                    "client create --id " + TARGET_CLIENT + " --type spa --url https://kc.example.org --declare-type");
            String offline = String.join(
                    "\n",
                    shell.sendCommand(providerFor("role create --name viewer --description d --declare-type")
                                    .withInput("1")
                                    .build())
                            .lines());
            shell.sendCommand("connect local");

            String connected = String.join(
                    "\n",
                    shell.sendCommand(providerFor("role create --name editor --description d")
                                    .withInput("1")
                                    .build())
                            .lines());

            assertThat(offline).contains("Client 'shop'").contains("Client '" + TARGET_CLIENT + "'");
            assertThat(connected).contains("Client 'shop'").doesNotContain("Client '" + TARGET_CLIENT + "'");
        });
    }

    /**
     * The name of the realm has a placeholder: the default roles of the realm rendered for this target are neither
     * offered nor accepted, as offline, so that the files do not get a name valid on one environment only.
     */
    @Test
    void aTemplatedRealmNameDoesNotOfferTheRenderedDefaultRoles() {
        this.environment.put("KCC_VAR_env", "dev");
        contexts().run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));
            shell.sendCommand("realm create --folder shop --realm \"{{env}}-shop\" --format yaml");
            shell.sendCommand("connect local");

            String offered = offeredRoles(shell);

            assertThat(offered).contains(TARGET_ROLE + " — realm (Keycloak)").doesNotContain("default-roles-");
            assertThat(this.reads).containsExactly("dev-shop");
            assertThatThrownBy(() -> shell.sendCommand(
                            "group create --name others --realm-roles default-roles-dev-shop --client-roles none"
                                    + " --declare-type"))
                    .hasRootCauseMessage(
                            "Role 'default-roles-dev-shop' is neither defined in the realm files nor created by"
                                    + " Keycloak");
        });
    }

    @Test
    void offlineIsUnchanged() {
        contexts().run(context -> {
            ShellTestClient shell = shellOf(context);

            String offered = offeredRoles(shell);

            assertThat(offered)
                    .contains("offline_access — realm (Keycloak)")
                    .contains("default-roles-demo — realm")
                    .doesNotContain("default-roles-demo — realm (Keycloak)")
                    .contains("realm-management/view-users — client realm-management (Keycloak)")
                    .doesNotContain(TARGET_ROLE);
            assertThat(this.reads).isEmpty();
        });
    }

    @Test
    void anUnreachableTargetFallsBack() {
        this.unreachable = true;
        contexts().run(context -> {
            Outcome outcome = script(
                    context,
                    "connect local",
                    "group create --name team --realm-roles offline_access --client-roles none --declare-type",
                    "group create --name second --realm-roles offline_access --client-roles none");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output()).containsOnlyOnce(WARNING).contains("Group '/second' written");
            assertThat(outcome.output()).doesNotContain("local-password");
            assertThat(groups()).contains("offline_access");
        });
    }

    @Test
    void anAppliedImportReadsTheTargetAgain() {
        contexts().run(context -> {
            Outcome outcome = script(
                    context,
                    "connect local",
                    "group create --name team --realm-roles " + TARGET_ROLE + " --client-roles none --declare-type",
                    "group create --name second --realm-roles " + TARGET_ROLE + " --client-roles none",
                    "realm import --apply",
                    "group create --name third --realm-roles " + TARGET_ROLE + " --client-roles none");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(this.reads).containsExactly("demo", "demo");
        });
    }

    /**
     * Answers built-ins with a role and a client the reference realm does not have, or fails as unreachable; a dry
     * run finds one group to create, which an import applies.
     */
    private final class FakeConnection implements Connection {

        private final Target target;

        FakeConnection(final Target target) {
            this.target = target;
        }

        @Override
        public Target target() {
            return this.target;
        }

        @Override
        public String keycloakVersion() {
            return "26.5.3";
        }

        @Override
        public ImportReport dryRun(final List<ImportFile> files) {
            return new ImportReport(Map.of(
                    "demo",
                    List.of(new PlannedChange(ResourceType.GROUP, "/team", PlannedChange.Kind.CREATE, null, null))));
        }

        @Override
        public ImportReport apply(final List<ImportFile> files) {
            return dryRun(files);
        }

        @Override
        public ExtractedRealm extract(final String realm, final boolean withUsers) {
            throw new UnsupportedOperationException("no extraction in this test");
        }

        @Override
        public RealmSnapshot snapshot(final String realm) {
            throw new UnsupportedOperationException("no snapshot in this test");
        }

        @Override
        public ClientSecrets clientSecrets(final String realm) {
            throw new UnsupportedOperationException("no secret in this test");
        }

        @Override
        public BuiltIns builtIns(final String realm) {
            BuiltInsCompletionIT.this.reads.add(realm);
            if (BuiltInsCompletionIT.this.unreachable) {
                throw new KeycloakUnreachableException(this.target, "connection refused", null);
            }
            return new BuiltIns(
                    Set.of("account", "realm-management", TARGET_CLIENT),
                    Set.of("offline_access", "default-roles-" + realm.toLowerCase(Locale.ROOT), TARGET_ROLE),
                    Map.of("realm-management", Set.of("view-users", "manage-workflows")));
        }

        @Override
        public void close() {}
    }
}
