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

import io.github.doriangrelu.keycloak.config.AbstractImportIT;
import io.github.doriangrelu.keycloak.config.application.definition.ReadRealms;
import io.github.doriangrelu.keycloak.config.application.definition.RuleBook;
import io.github.doriangrelu.keycloak.config.infrastructure.cli.CommandLineConfiguration;
import io.github.doriangrelu.keycloak.config.infrastructure.cli.ShellAdaptersConfiguration;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.KeycloakBuilder;
import org.keycloak.admin.client.resource.ClientResource;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.GroupRepresentation;
import org.keycloak.representations.idm.RealmRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;
import org.keycloak.representations.idm.authorization.ResourceRepresentation;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.shell.core.ShellRunner;
import org.springframework.shell.core.autoconfigure.SpringShellAutoConfiguration;
import org.springframework.shell.core.command.CommandParser;
import org.springframework.shell.core.command.CommandRegistry;
import org.testcontainers.containers.GenericContainer;

/** {@code client diff}, {@code role diff}, {@code group diff} and {@code realm diff} against a real Keycloak. */
@Timeout(value = 300, unit = TimeUnit.SECONDS)
class DiffKeycloakIT {

    private static final GenericContainer<?> KEYCLOAK = AbstractImportIT.KEYCLOAK_CONTAINER;
    private static final String URL = System.getProperty("keycloak.url");
    private static final String ADMIN = KEYCLOAK.getEnvMap().get("KEYCLOAK_ADMIN");
    private static final String ADMIN_PASSWORD = KEYCLOAK.getEnvMap().get("KEYCLOAK_ADMIN_PASSWORD");

    private static final String CONSOLE_REALM = "shell-diff-console-it";
    private static final String DEFAULTS_REALM = "shell-diff-defaults-it";
    private static final String EXTRACT_REALM = "shell-diff-extract-it";
    private static final String HAND_REALM = "shell-diff-hand-it";
    private static final Set<String> REALMS = Set.of(CONSOLE_REALM, DEFAULTS_REALM, EXTRACT_REALM, HAND_REALM);
    private static final String GOOGLE_SECRET = "google-secret-value-diff-3e8b1c";
    private static final String SHOP_SECRET = "shop-secret-value-diff-4c1a9e";
    private static final String API_SECRET = "api-secret-value-diff-7b2d0f";

    @TempDir
    Path root;

    @BeforeAll
    static void createTheRealmToExtract() {
        removeTheRealms();
        try (Keycloak admin = admin()) {
            RealmRepresentation realm = new RealmRepresentation();
            realm.setRealm(EXTRACT_REALM);
            realm.setEnabled(true);
            realm.setDisplayName("Diffed shop");
            realm.setLoginWithEmailAllowed(false);
            admin.realms().create(realm);
            RealmResource created = admin.realm(EXTRACT_REALM);

            // a custom flow, bound to a client below
            created.flows().copy("browser", Map.of("newName", "custom browser")).close();
            String flowId = created.flows().getFlows().stream()
                    .filter(flow -> "custom browser".equals(flow.getAlias()))
                    .findFirst()
                    .orElseThrow()
                    .getId();

            ClientRepresentation shop = new ClientRepresentation();
            shop.setClientId("shop");
            shop.setPublicClient(false);
            shop.setSecret(SHOP_SECRET);
            shop.setRedirectUris(List.of("https://shop.example.org/*", "https://shop.example.org/callback"));
            shop.setWebOrigins(List.of("https://shop.example.org"));
            shop.setAuthenticationFlowBindingOverrides(Map.of("browser", flowId));
            created.clients().create(shop).close();

            // a client with Authorization Services, its default resource, policy and permission, and one more
            ClientRepresentation api = new ClientRepresentation();
            api.setClientId("api");
            api.setPublicClient(false);
            api.setSecret(API_SECRET);
            api.setServiceAccountsEnabled(true);
            api.setAuthorizationServicesEnabled(true);
            created.clients().create(api).close();
            String apiId = created.clients().findByClientId("api").getFirst().getId();
            ResourceRepresentation orders = new ResourceRepresentation();
            orders.setName("orders");
            orders.setUris(Set.of("/orders/*"));
            created.clients()
                    .get(apiId)
                    .authorization()
                    .resources()
                    .create(orders)
                    .close();

            created.roles().create(role("manager"));
            String shopId = created.clients().findByClientId("shop").getFirst().getId();
            created.clients().get(shopId).roles().create(role("viewer"));

            GroupRepresentation staff = new GroupRepresentation();
            staff.setName("staff");
            created.groups().add(staff).close();
            String staffId = created.getGroupByPath("/staff").getId();
            GroupRepresentation admins = new GroupRepresentation();
            admins.setName("admins");
            created.groups().group(staffId).subGroup(admins).close();
            String adminsId = created.getGroupByPath("/staff/admins").getId();
            created.groups()
                    .group(adminsId)
                    .roles()
                    .realmLevel()
                    .add(List.of(created.roles().get("manager").toRepresentation()));
            created.groups()
                    .group(adminsId)
                    .roles()
                    .clientLevel(shopId)
                    .add(List.of(
                            created.clients().get(shopId).roles().get("viewer").toRepresentation()));
        }
    }

    /** The realms live in the container shared by the other ITs: they are removed. */
    @AfterAll
    static void removeTheRealms() {
        try (Keycloak admin = admin()) {
            admin.realms().findAll().stream()
                    .filter(realm -> REALMS.contains(realm.getRealm()))
                    .forEach(realm -> admin.realm(realm.getRealm()).remove());
        }
    }

    private ApplicationContextRunner shellContexts() throws Exception {
        Files.writeString(
                this.root.resolve("kcc-targets.yaml"),
                "targets:\n  local:\n    url: " + URL + "\n    user: " + ADMIN + "\n",
                StandardCharsets.UTF_8);
        Map<String, String> environment = Map.of("KCC_LOCAL_PASSWORD", ADMIN_PASSWORD);
        return new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withConfiguration(AutoConfigurations.of(SpringShellAutoConfiguration.class))
                .withUserConfiguration(
                        CommandLineConfiguration.class,
                        ShellCommandConfiguration.class,
                        ShellAdaptersConfiguration.class)
                .withBean(EnvironmentVariables.class, () -> environment::get)
                .withPropertyValues(
                        "run.operation=SHELL",
                        "shell.root=" + this.root.toString().replace('\\', '/'));
    }

    /** What a launch gave: the exit code and what it printed. */
    private record Outcome(int exitCode, String output) {}

    private Outcome script(final ApplicationContext context, final String... lines) throws Exception {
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

    /** A realm folder with a realm file and a client file, then imported on the target. */
    private void writeAndImport(final String realm, final String clients) throws Exception {
        Path folder = Files.createDirectories(this.root.resolve(realm));
        Files.writeString(
                folder.resolve("00-realm.yaml"), "realm: " + realm + "\nenabled: true\n", StandardCharsets.UTF_8);
        Files.writeString(
                folder.resolve("20-clients.yaml"), "realm: " + realm + "\n" + clients, StandardCharsets.UTF_8);
        shellContexts().run(context -> {
            Outcome outcome = script(
                    context,
                    "connect local",
                    "realm open " + realm,
                    "realm import --apply --var shopSecret=" + SHOP_SECRET);
            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
        });
    }

    /** The text of the diff of an element: its header and the lines that follow, up to the next command. */
    private static String diffOf(final String output, final String header) {
        int start = output.indexOf(header);
        assertThat(start).as(output).isNotNegative();
        List<String> lines = new ArrayList<>();
        for (String line : output.substring(start).split("\n")) {
            if (!lines.isEmpty() && !line.startsWith(" ") && !isSectionTitle(line)) {
                break;
            }
            lines.add(line);
        }
        return String.join("\n", lines);
    }

    private static boolean isSectionTitle(final String line) {
        return line.equals("In Keycloak, not in the files:")
                || line.equals("In the files, not in Keycloak:")
                || line.equals("Different:")
                || line.equals("Not compared:")
                || line.equals("No difference");
    }

    /** Review point 2: a change made in the console appears in the right section, with the key as in the files. */
    @Test
    void aConsoleChangeAppears() throws Exception {
        writeAndImport(CONSOLE_REALM, """
                clients:
                  - clientId: shop
                    publicClient: true
                    redirectUris:
                      - https://shop.example.org/*
                    webOrigins:
                      - https://shop.example.org
                """);
        String header = "Client 'shop' on local, compared with the files of '" + CONSOLE_REALM + "':";
        shellContexts().run(context -> {
            Outcome outcome = script(context, "connect local", "realm open " + CONSOLE_REALM, "client diff shop");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(diffOf(outcome.output(), header)).isEqualTo(header + "\nNo difference");
        });

        try (Keycloak admin = admin()) {
            RealmResource realm = admin.realm(CONSOLE_REALM);
            ClientResource shop = realm.clients()
                    .get(realm.clients().findByClientId("shop").getFirst().getId());
            ClientRepresentation changed = shop.toRepresentation();
            changed.setFrontchannelLogout(!Boolean.TRUE.equals(changed.isFrontchannelLogout()));
            changed.setRedirectUris(List.of("https://shop.example.org/*", "http://localhost:3000/*"));
            shop.update(changed);
        }

        shellContexts().run(context -> {
            Outcome outcome = script(context, "connect local", "realm open " + CONSOLE_REALM, "client diff shop");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            String diff = diffOf(outcome.output(), header);
            assertThat(diff)
                    .contains("In Keycloak, not in the files:\n  frontchannelLogout: ")
                    .contains("Different:\n  redirectUris: files [https://shop.example.org/*] | Keycloak [")
                    .contains("http://localhost:3000/*")
                    .doesNotContain("In the files, not in Keycloak:");
        });
    }

    /** Review point 1: a default value written in the files is not missing from Keycloak. */
    @Test
    void defaultsInTheFilesAreNotMissing() throws Exception {
        writeAndImport(DEFAULTS_REALM, """
                clients:
                  - clientId: shop
                    enabled: true
                    publicClient: false
                    standardFlowEnabled: true
                    implicitFlowEnabled: false
                    secret: "{{shopSecret}}"
                    redirectUris:
                      - https://shop.example.org/*
                    webOrigins:
                      - https://shop.example.org
                """);
        String clientHeader = "Client 'shop' on local, compared with the files of '" + DEFAULTS_REALM + "':";
        String realmHeader =
                "Realm '" + DEFAULTS_REALM + "' on local, compared with the files of '" + DEFAULTS_REALM + "':";
        shellContexts().run(context -> {
            Outcome outcome =
                    script(context, "connect local", "realm open " + DEFAULTS_REALM, "client diff shop", "realm diff");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(diffOf(outcome.output(), clientHeader))
                    .isEqualTo(clientHeader + "\nNot compared:\n  secret (a secret)");
            assertThat(diffOf(outcome.output(), realmHeader)).isEqualTo(realmHeader + "\nNo difference");
            assertThat(outcome.output()).doesNotContain(SHOP_SECRET);
        });
    }

    /** Review point 5: right after the extraction, every diff of the extracted realm finds no difference. */
    @Test
    void rightAfterExtractEveryDiffSaysNoDifference() throws Exception {
        String[] commands = {
            "client diff shop",
            "client diff api",
            "role diff manager",
            "role diff viewer --client shop",
            "group diff /staff",
            "group diff /staff/admins",
            "realm diff"
        };
        String[] headers = {
            "Client 'shop'",
            "Client 'api'",
            "Role 'manager'",
            "Role 'viewer' of client 'shop'",
            "Group '/staff'",
            "Group '/staff/admins'",
            "Realm '" + EXTRACT_REALM + "'"
        };
        shellContexts().run(context -> {
            List<String> lines = new ArrayList<>(List.of("connect local", "realm extract " + EXTRACT_REALM));
            lines.addAll(List.of(commands));
            Outcome outcome = script(context, lines.toArray(String[]::new));

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            List<String> withDifferences = new ArrayList<>();
            for (String header : headers) {
                String full = header + " on local, compared with the files of '" + EXTRACT_REALM + "':";
                String diff = diffOf(outcome.output(), full);
                List<String> body = List.of(diff.split("\n")).subList(1, diff.split("\n").length);
                // only the secrets may be left out of the comparison
                boolean noDifference = body.equals(List.of("No difference"))
                        || (body.getFirst().equals("Not compared:")
                                && body.subList(1, body.size()).stream()
                                        .allMatch(line -> line.endsWith(" (a secret)")));
                if (!noDifference) {
                    withDifferences.add(diff);
                }
            }
            assertThat(withDifferences).as(outcome.output()).isEmpty();
            assertThat(outcome.output()).doesNotContain(SHOP_SECRET, API_SECRET, "**********");
        });
    }

    /**
     * A realm written by hand, with what Keycloak serializes on its own left out (the defaults of a protocol mapper,
     * of an identity provider, of a client scope, the derived keys of a role): every diff finds no difference once it
     * is imported.
     */
    @Test
    void aHandWrittenRealmHasNoDifferenceOnceImported() throws Exception {
        Path folder = Files.createDirectories(this.root.resolve(HAND_REALM));
        Files.writeString(folder.resolve("00-realm.yaml"), """
                realm: %s
                enabled: true
                identityProviders:
                  - alias: google
                    providerId: google
                    config:
                      clientId: google-client
                      clientSecret: "{{googleClientSecret}}"
                clientScopes:
                  - name: shop-scope
                    protocol: openid-connect
                    attributes:
                      include.in.token.scope: "true"
                """.formatted(HAND_REALM), StandardCharsets.UTF_8);
        Files.writeString(folder.resolve("20-clients.yaml"), """
                realm: %s
                clients:
                  - clientId: shop
                    publicClient: true
                    redirectUris:
                      - https://shop.example.org/*
                    webOrigins:
                      - https://shop.example.org
                    protocolMappers:
                      - name: audience
                        protocol: openid-connect
                        protocolMapper: oidc-audience-mapper
                        config:
                          included.client.audience: shop
                          access.token.claim: "true"
                """.formatted(HAND_REALM), StandardCharsets.UTF_8);
        Files.writeString(folder.resolve("30-roles.yaml"), """
                realm: %s
                roles:
                  realm:
                    - name: manager
                    - name: boss
                      composites:
                        realm:
                          - manager
                  client:
                    shop:
                      - name: viewer
                        description: Viewers
                """.formatted(HAND_REALM), StandardCharsets.UTF_8);
        Files.writeString(folder.resolve("40-groups.yaml"), """
                realm: %s
                groups:
                  - name: staff
                    attributes:
                      team:
                        - blue
                    realmRoles:
                      - manager
                """.formatted(HAND_REALM), StandardCharsets.UTF_8);
        String[] commands = {
            "client diff shop",
            "role diff manager",
            "role diff boss",
            "role diff viewer --client shop",
            "group diff /staff",
            "realm diff"
        };
        String[] headers = {
            "Client 'shop'",
            "Role 'manager'",
            "Role 'boss'",
            "Role 'viewer' of client 'shop'",
            "Group '/staff'",
            "Realm '" + HAND_REALM + "'"
        };
        shellContexts().run(context -> {
            List<String> lines = new ArrayList<>(List.of(
                    "connect local",
                    "realm open " + HAND_REALM,
                    "realm import --apply --var googleClientSecret=" + GOOGLE_SECRET));
            lines.addAll(List.of(commands));
            Outcome outcome = script(context, lines.toArray(String[]::new));

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            List<String> withDifferences = new ArrayList<>();
            for (String header : headers) {
                String full = header + " on local, compared with the files of '" + HAND_REALM + "':";
                String diff = diffOf(outcome.output(), full);
                if (!diff.equals(full + "\nNo difference")) {
                    withDifferences.add(diff);
                }
            }
            assertThat(withDifferences).as(outcome.output()).isEmpty();
            assertThat(outcome.output()).doesNotContain(GOOGLE_SECRET);
        });
    }

    private static RoleRepresentation role(final String name) {
        RoleRepresentation role = new RoleRepresentation();
        role.setName(name);
        return role;
    }

    private static Keycloak admin() {
        return KeycloakBuilder.builder()
                .serverUrl(URL)
                .realm("master")
                .clientId("admin-cli")
                .username(ADMIN)
                .password(ADMIN_PASSWORD)
                .build();
    }
}
