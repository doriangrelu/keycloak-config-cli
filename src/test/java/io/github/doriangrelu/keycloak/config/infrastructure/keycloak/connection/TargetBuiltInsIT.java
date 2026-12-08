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

package io.github.doriangrelu.keycloak.config.infrastructure.keycloak.connection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.github.doriangrelu.keycloak.config.AbstractImportIT;
import io.github.doriangrelu.keycloak.config.application.definition.Connection;
import io.github.doriangrelu.keycloak.config.application.definition.RealmNotFoundOnTargetException;
import io.github.doriangrelu.keycloak.config.domain.definition.GrantType;
import io.github.doriangrelu.keycloak.config.domain.definition.Target;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.BuiltIns;
import io.github.doriangrelu.keycloak.config.infrastructure.cli.ExitCodeResolver;
import io.github.doriangrelu.keycloak.config.infrastructure.cli.ShellAdaptersConfiguration;
import io.github.doriangrelu.keycloak.config.infrastructure.keycloak.client.ClientKeycloakMapper;
import io.github.doriangrelu.keycloak.config.infrastructure.keycloak.role.RoleKeycloakMapper;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.KeycloakBuilder;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.RealmRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.testcontainers.containers.GenericContainer;

/** The roles and clients Keycloak creates, read from a realm of a connected target. */
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class TargetBuiltInsIT {

    private static final GenericContainer<?> KEYCLOAK = AbstractImportIT.KEYCLOAK_CONTAINER;
    private static final String URL = System.getProperty("keycloak.url");
    private static final String ADMIN = KEYCLOAK.getEnvMap().get("KEYCLOAK_ADMIN");
    private static final String ADMIN_PASSWORD = KEYCLOAK.getEnvMap().get("KEYCLOAK_ADMIN_PASSWORD");

    private static final String REALM = "target-built-ins";

    private static ConfigurableEnvironment mainEnvironment;

    @BeforeAll
    static void createTheRealm() {
        GenericApplicationContext main = new GenericApplicationContext();
        TestPropertyValues.of("run.operation=SHELL").applyTo(main);
        new ConfigDataApplicationContextInitializer().initialize(main);
        mainEnvironment = main.getEnvironment();
        removeTheRealm();
        try (Keycloak admin = admin()) {
            RealmRepresentation realm = new RealmRepresentation();
            realm.setRealm(REALM);
            realm.setEnabled(true);
            admin.realms().create(realm);
            RealmResource created = admin.realm(REALM);

            RoleRepresentation manager = new RoleRepresentation();
            manager.setName("manager");
            created.roles().create(manager);

            ClientRepresentation shop = new ClientRepresentation();
            shop.setClientId("shop");
            created.clients().create(shop).close();
            String shopId = created.clients().findByClientId("shop").get(0).getId();
            RoleRepresentation viewer = new RoleRepresentation();
            viewer.setName("viewer");
            created.clients().get(shopId).roles().create(viewer);
        }
    }

    /** The realm lives in the container shared by the other ITs: it is removed. */
    @AfterAll
    static void removeTheRealm() {
        try (Keycloak admin = admin()) {
            admin.realms().findAll().stream()
                    .filter(realm -> REALM.equals(realm.getRealm()))
                    .forEach(realm -> admin.realm(realm.getRealm()).remove());
        }
    }

    @Test
    void keycloakRealmRolesAreRead() {
        try (Connection connection = connect()) {
            assertThat(connection.builtIns(REALM).realmRoles())
                    .contains("offline_access", "uma_authorization", "default-roles-" + REALM);
        }
    }

    @Test
    void keycloakClientsAndTheirRolesAreRead() {
        try (Connection connection = connect()) {
            BuiltIns builtIns = connection.builtIns(REALM);

            assertThat(builtIns.clientIds()).contains("realm-management", "account", "broker");
            assertThat(builtIns.clientRoles().get("realm-management")).contains("view-users", "manage-users");
            assertThat(builtIns.clientRoles()).containsKey("account");
        }
    }

    @Test
    void handMadeElementsAreNotRead() {
        try (Connection connection = connect()) {
            BuiltIns builtIns = connection.builtIns(REALM);

            assertThat(builtIns.realmRoles()).doesNotContain("manager");
            assertThat(builtIns.clientIds()).doesNotContain("shop");
            assertThat(builtIns.clientRoles()).doesNotContainKey("shop");
            assertThat(builtIns.clientRoles().values().stream().flatMap(Set::stream))
                    .doesNotContain("viewer");
        }
    }

    @Test
    void theSameRulesAsTheImport() {
        try (Connection connection = connect()) {
            BuiltIns builtIns = connection.builtIns(REALM);
            var context = ((TargetConnection) connection).context();
            ClientKeycloakMapper clients = context.getBean(ClientKeycloakMapper.class);
            RoleKeycloakMapper roles = context.getBean(RoleKeycloakMapper.class);

            try (Keycloak admin = admin()) {
                RealmResource realm = admin.realm(REALM);
                List<ClientRepresentation> all = realm.clients().findAll();
                for (ClientRepresentation client : all) {
                    assertThat(builtIns.clientIds().contains(client.getClientId()))
                            .as("client %s", client.getClientId())
                            .isEqualTo(clients.toClient(client).isOwnedByKeycloak(REALM));
                }
                for (RoleRepresentation role : realm.roles().list(false)) {
                    assertThat(builtIns.realmRoles().contains(role.getName()))
                            .as("realm role %s", role.getName())
                            .isEqualTo(roles.toRole(role, null).isOwnedByKeycloak(REALM));
                }
                for (ClientRepresentation client : all) {
                    for (RoleRepresentation role :
                            realm.clients().get(client.getId()).roles().list(false)) {
                        assertThat(builtIns.clientRoles()
                                        .getOrDefault(client.getClientId(), Set.of())
                                        .contains(role.getName()))
                                .as("role %s of %s", role.getName(), client.getClientId())
                                .isEqualTo(
                                        roles.toRole(role, client.getClientId()).isOwnedByKeycloak(REALM));
                    }
                }
            }
        }
    }

    @Test
    void anUnknownRealmFailsWithCode4() {
        try (Connection connection = connect()) {
            Throwable failure = catchThrowable(() -> connection.builtIns("no-such-realm"));

            assertThat(failure)
                    .isInstanceOf(RealmNotFoundOnTargetException.class)
                    .hasMessage(
                            "Realm 'no-such-realm' not found on local: check the 'realm' key of the files, or run 'realm import' to create it");
            assertThat(ExitCodeResolver.resolve(failure).code()).isEqualTo(4);
        }
    }

    private static Connection connect() {
        return new ChildContextKeycloakConnector(mainEnvironment, ShellAdaptersConfiguration.defaultImportOptions())
                .connect(passwordTarget(), ADMIN_PASSWORD);
    }

    private static Target passwordTarget() {
        return new Target(
                "local",
                URL,
                "master",
                "admin-cli",
                GrantType.PASSWORD,
                Optional.of(ADMIN),
                true,
                Duration.ofSeconds(5));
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
