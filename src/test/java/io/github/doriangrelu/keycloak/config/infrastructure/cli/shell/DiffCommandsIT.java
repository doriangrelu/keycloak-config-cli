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

import io.github.doriangrelu.keycloak.config.application.definition.ClientSecrets;
import io.github.doriangrelu.keycloak.config.application.definition.Connection;
import io.github.doriangrelu.keycloak.config.application.definition.ExtractedRealm;
import io.github.doriangrelu.keycloak.config.application.definition.ReadRealms;
import io.github.doriangrelu.keycloak.config.application.definition.RealmNotFoundOnTargetException;
import io.github.doriangrelu.keycloak.config.application.definition.RealmSnapshot;
import io.github.doriangrelu.keycloak.config.application.definition.RuleBook;
import io.github.doriangrelu.keycloak.config.application.definition.port.KeycloakConnector;
import io.github.doriangrelu.keycloak.config.application.importation.ImportFile;
import io.github.doriangrelu.keycloak.config.application.importation.ImportReport;
import io.github.doriangrelu.keycloak.config.domain.definition.Target;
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
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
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
 * {@code client diff}, {@code role diff}, {@code group diff} and {@code realm diff} through the real launcher and
 * through the interactive shell, on the real definition files, with a double of the connection to Keycloak (see
 * {@code DiffKeycloakIT} for a real one).
 */
@Timeout(value = 60, unit = TimeUnit.SECONDS)
class DiffCommandsIT {

    private static final String SECRET = "m4rk3r-shop-s3cr3t-never-printed";
    private static final String GIVEN_SECRET = "m4rk3r-given-smtp-never-printed";

    /** The realm as Keycloak has it, defaults included. */
    private static final String RAW = """
            {"realm":"demo","enabled":true,"displayName":"Demo shop","sslRequired":"external",
             "clients":[
              {"clientId":"shop","enabled":true,"publicClient":false,"secret":"{{shopSecret}}",
               "rootUrl":"https://shop.example.org","baseUrl":"/home","frontchannelLogout":true,
               "redirectUris":["https://shop.example.org/*","http://localhost/*"],"attributes":{}},
              {"clientId":"web","enabled":true,"publicClient":true,"redirectUris":["https://web.example.org/*"]}],
             "roles":{"realm":[{"name":"manager","description":"Managers"}],
                      "client":{"shop":[{"name":"viewer","description":"Old viewers"}]}},
             "groups":[{"name":"staff","subGroups":[{"name":"admins","realmRoles":["manager","auditor"]}]}]}
            """;

    /** The same realm normalized: the defaults of Keycloak are left out. */
    private static final String NORMALIZED = """
            {"realm":"demo","displayName":"Demo shop","loginTheme":"custom",
             "clients":[
              {"clientId":"shop","secret":"{{shopSecret}}","rootUrl":"https://shop.example.org","baseUrl":"/home",
               "frontchannelLogout":true,"redirectUris":["https://shop.example.org/*","http://localhost/*"]},
              {"clientId":"web","publicClient":true,"redirectUris":["https://web.example.org/*"]}],
             "roles":{"realm":[{"name":"manager","description":"Managers"}],
                      "client":{"shop":[{"name":"viewer","description":"Old viewers"}]}},
             "groups":[{"name":"staff","subGroups":[{"name":"admins","realmRoles":["manager","auditor"]}]}]}
            """;

    @TempDir
    Path root;

    private final Map<String, String> environment = new HashMap<>();
    /** The calls the double was given. */
    private final List<String> calls = new ArrayList<>();

    private final KeycloakConnector connector = (target, secret) -> new FakeConnection(target);

    @BeforeEach
    void writeARealmAndTheTargets() throws IOException {
        Path demo = Files.createDirectories(this.root.resolve("demo"));
        Files.writeString(
                demo.resolve("00-realm.yaml"),
                "realm: demo\nenabled: true\ndisplayName: Demo\n",
                StandardCharsets.UTF_8);
        Files.writeString(demo.resolve("20-clients.yaml"), """
                realm: demo
                clients:
                  - clientId: shop
                    publicClient: false
                    secret: "{{shopSecret}}"
                    rootUrl: "{{shopUrl:https://shop.example.org}}"
                    baseUrl: "{{shopBase}}"
                    redirectUris:
                      - https://shop.example.org/*
                    attributes:
                      pkce.code.challenge.method: S256
                  - clientId: web
                    publicClient: true
                    redirectUris:
                      - https://web.example.org/*
                """, StandardCharsets.UTF_8);
        Files.writeString(demo.resolve("30-roles.yaml"), """
                realm: demo
                roles:
                  realm:
                    - name: manager
                      description: Managers
                  client:
                    shop:
                      - name: viewer
                        description: Viewers
                """, StandardCharsets.UTF_8);
        Files.writeString(demo.resolve("40-groups.yaml"), """
                realm: demo
                groups:
                  - name: staff
                    subGroups:
                      - name: admins
                        realmRoles:
                          - manager
                """, StandardCharsets.UTF_8);
        Files.writeString(
                this.root.resolve("kcc-targets.yaml"),
                "targets:\n" + "  local:\n" + "    url: http://local.test:8080\n" + "    user: admin\n",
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

    private Outcome script(final ApplicationContext context, final String... lines) throws IOException {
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
                context.getBeanProvider(ShellRunner.class),
                new PrintWriter(output, true),
                context.getBean(ConnectionCommands.class));
        launcher.run(new DefaultApplicationArguments());
        return new Outcome(launcher.getExitCode(), output.toString().replace("\r\n", "\n"));
    }

    private Map<String, String> contentOf(final String folder) throws IOException {
        Map<String, String> content = new TreeMap<>();
        try (Stream<Path> files = Files.list(this.root.resolve(folder))) {
            for (Path file : files.toList()) {
                content.put(file.getFileName().toString(), Files.readString(file, StandardCharsets.UTF_8));
            }
        }
        return content;
    }

    @Test
    void clientDiffPrintsTheSections() throws IOException {
        String expected = """
                Client 'shop' on local, compared with the files of 'demo':
                In Keycloak, not in the files:
                  frontchannelLogout: true
                In the files, not in Keycloak:
                  attributes."pkce.code.challenge.method": S256
                Different:
                  redirectUris: files [https://shop.example.org/*] | Keycloak [https://shop.example.org/*, http://localhost/*]
                Not compared:
                  baseUrl (variable 'shopBase' has no value)
                  secret (a secret)
                """;
        contexts().run(context -> {
            Outcome outcome = script(context, "connect local", "realm open demo", "client diff shop");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output()).contains(expected);
            assertThat(this.calls).containsExactly("snapshot demo");
        });
        contexts().run(context -> {
            ShellTestClient shell =
                    new ShellTestClient(context.getBean(CommandParser.class), context.getBean(CommandRegistry.class));
            shell.sendCommand("connect local");
            shell.sendCommand("realm open demo");

            String output =
                    String.join("\n", shell.sendCommand("client diff shop").lines());

            assertThat(output + "\n").contains(expected);
        });
    }

    @Test
    void roleDiffWithClient() throws IOException {
        contexts().run(context -> {
            Outcome outcome = script(
                    context, "connect local", "realm open demo", "role diff viewer --client shop", "role diff manager");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output()).contains("""
                            Role 'viewer' of client 'shop' on local, compared with the files of 'demo':
                            Different:
                              description: files Viewers | Keycloak Old viewers
                            """).contains("""
                            Role 'manager' on local, compared with the files of 'demo':
                            No difference
                            """);
        });
    }

    @Test
    void groupDiffBySubgroupPath() throws IOException {
        contexts().run(context -> {
            Outcome outcome = script(context, "connect local", "realm open demo", "group diff /staff/admins");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output()).contains("""
                    Group '/staff/admins' on local, compared with the files of 'demo':
                    Different:
                      realmRoles: files [manager] | Keycloak [manager, auditor]
                    """);
        });
    }

    @Test
    void realmDiffLeavesElementsOut() throws IOException {
        contexts().run(context -> {
            Outcome outcome = script(context, "connect local", "realm open demo", "realm diff");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            String diff = outcome.output().substring(outcome.output().indexOf("Realm 'demo' on local"));
            assertThat(diff)
                    .isEqualTo("""
                            Realm 'demo' on local, compared with the files of 'demo':
                            In Keycloak, not in the files:
                              loginTheme: custom
                            Different:
                              displayName: files Demo | Keycloak Demo shop
                            """)
                    .doesNotContain("clients")
                    .doesNotContain("roles")
                    .doesNotContain("groups")
                    .doesNotContain("sslRequired");
        });
    }

    @Test
    void noDifferenceSaysSo() throws IOException {
        contexts().run(context -> {
            Outcome outcome = script(context, "connect local", "realm open demo", "client diff web");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output()).endsWith("""
                            Client 'web' on local, compared with the files of 'demo':
                            No difference
                            """);
        });
    }

    @Test
    void anElementMissingOnOneSideFailsWithCode2() throws IOException {
        contexts().run(context -> {
            Outcome outcome = script(context, "connect local", "realm open demo", "client diff absent");

            assertThat(outcome.exitCode()).isEqualTo(2);
            assertThat(outcome.output()).contains("Client 'absent' is not in the files of 'demo'");
        });
        contexts().run(context -> {
            Outcome outcome = script(context, "connect local", "realm open demo", "role diff viewer");

            assertThat(outcome.exitCode()).isEqualTo(2);
            assertThat(outcome.output()).contains("Role 'viewer' is not in the files of 'demo'");
        });
    }

    @Test
    void notConnectedFailsWithCode2() throws IOException {
        contexts().run(context -> {
            Outcome outcome = script(context, "realm open demo", "client diff shop");

            assertThat(outcome.exitCode()).isEqualTo(2);
            assertThat(outcome.output()).contains("Not connected: use 'connect <target>'");
            assertThat(this.calls).isEmpty();
        });
    }

    @Test
    void noRealmOpenedFailsWithCode2() throws IOException {
        contexts().run(context -> {
            Outcome outcome = script(context, "connect local", "realm diff");

            assertThat(outcome.exitCode()).isEqualTo(2);
            assertThat(outcome.output()).contains("No realm opened: use 'realm open <folder>'");
            assertThat(this.calls).isEmpty();
        });
    }

    @Test
    void aGivenVarIsUsed() throws IOException {
        contexts().run(context -> {
            Outcome outcome =
                    script(context, "connect local", "realm open demo", "client diff shop --var shopBase=/home");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output())
                    .contains("Client 'shop' on local")
                    .doesNotContain("baseUrl")
                    .doesNotContain("shopBase' has no value");
            assertThat(context.getBean(ShellSession.class).variables().get("shopBase"))
                    .isEmpty();
        });
    }

    @Test
    void noSecretValueInTheOutput() throws IOException {
        this.environment.put("KCC_VAR_shopSecret", SECRET);
        contexts().run(context -> {
            Outcome outcome = script(
                    context,
                    "connect local",
                    "realm open demo",
                    "client diff shop --var shopSecret=" + GIVEN_SECRET,
                    "realm diff --var shopSecret=" + GIVEN_SECRET);

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output())
                    .contains("secret (a secret)")
                    .doesNotContain(SECRET)
                    .doesNotContain(GIVEN_SECRET);
        });
    }

    @Test
    void nothingIsWritten() throws IOException {
        Map<String, String> before = contentOf("demo");
        contexts().run(context -> {
            Outcome outcome = script(
                    context,
                    "connect local",
                    "realm open demo",
                    "client diff shop",
                    "role diff viewer --client shop",
                    "group diff /staff/admins",
                    "realm diff");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(this.calls).containsOnly("snapshot demo").hasSize(4);
        });
        assertThat(contentOf("demo")).isEqualTo(before);
    }

    /** Gives the snapshot of the realm of the test, records the calls, and fails on anything else. */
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
            DiffCommandsIT.this.calls.add("dry-run");
            throw new UnsupportedOperationException("no dry run in a diff");
        }

        @Override
        public ImportReport apply(final List<ImportFile> files) {
            DiffCommandsIT.this.calls.add("apply");
            throw new UnsupportedOperationException("no import in a diff");
        }

        @Override
        public ExtractedRealm extract(final String realm, final boolean withUsers) {
            DiffCommandsIT.this.calls.add("extract");
            throw new UnsupportedOperationException("no extraction in a diff");
        }

        @Override
        public RealmSnapshot snapshot(final String realm) {
            DiffCommandsIT.this.calls.add("snapshot " + realm);
            if (!"demo".equals(realm)) {
                throw new RealmNotFoundOnTargetException(realm, this.target);
            }
            return new RealmSnapshot(NORMALIZED, RAW);
        }

        @Override
        public ClientSecrets clientSecrets(final String realm) {
            DiffCommandsIT.this.calls.add("secrets");
            throw new UnsupportedOperationException("no secret in a diff");
        }

        @Override
        public io.github.doriangrelu.keycloak.config.domain.definition.rules.BuiltIns builtIns(final String realm) {
            throw new UnsupportedOperationException("no built-ins in this test");
        }

        @Override
        public void close() {}
    }
}
