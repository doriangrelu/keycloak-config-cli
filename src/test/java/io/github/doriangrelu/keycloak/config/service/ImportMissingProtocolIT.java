/*-
 * ---license-start
 * keycloak-config-cli
 * ---
 * Copyright (C) 2017 - 2021 adorsys GmbH & Co. KG @ https://adorsys.com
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
package io.github.doriangrelu.keycloak.config.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.doriangrelu.keycloak.config.AbstractImportIT;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.ClientScopeRepresentation;
import org.keycloak.representations.idm.ProtocolMapperRepresentation;
import org.keycloak.representations.idm.RealmRepresentation;

/** Client scopes and protocol mappers written without {@code protocol} take Keycloak's default, openid-connect. */
class ImportMissingProtocolIT extends AbstractImportIT {

    private static final String REALM_NAME = "realmWithMissingProtocol";
    private static final String OPENID_CONNECT = "openid-connect";

    ImportMissingProtocolIT() {
        this.resourcePath = "import-files/missing-protocol";
    }

    @Test
    @Order(0)
    void createsClientScopeWithoutProtocolAsOpenIdConnect() throws IOException {
        doImport("00_create_realm_with_client_scope_without_protocol.json");

        ClientScopeRepresentation scope = clientScope("scope_without_protocol");
        assertThat(scope.getProtocol()).isEqualTo(OPENID_CONNECT);
        assertThat(scope.getProtocolMappers())
                .extracting(ProtocolMapperRepresentation::getName, ProtocolMapperRepresentation::getProtocol)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("scope_mapper_without_protocol", OPENID_CONNECT));
    }

    @Test
    @Order(1)
    void reimportingClientScopeWithoutProtocolChangesNothing() throws IOException {
        doImport("00_create_realm_with_client_scope_without_protocol.json");

        assertThat(lastImport.plan(REALM_NAME)).isEmpty();
    }

    @Test
    @Order(2)
    void createsClientProtocolMapperWithoutProtocolAsOpenIdConnect() throws IOException {
        doImport("01_update_realm__add_client_with_protocol_mapper_without_protocol.json");

        assertThat(client("client_with_mapper_without_protocol").getProtocolMappers())
                .extracting(ProtocolMapperRepresentation::getName, ProtocolMapperRepresentation::getProtocol)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("client_mapper_without_protocol", OPENID_CONNECT));
    }

    @Test
    @Order(3)
    void reimportingClientProtocolMapperWithoutProtocolChangesNothing() throws IOException {
        doImport("01_update_realm__add_client_with_protocol_mapper_without_protocol.json");

        assertThat(lastImport.plan(REALM_NAME)).isEmpty();
    }

    @Test
    @Order(4)
    void addsClientProtocolMapperWithoutProtocolToExistingClient() throws IOException {
        doImport("02_update_realm__add_protocol_mapper_without_protocol_to_client.json");
        doImport("02_update_realm__add_protocol_mapper_without_protocol_to_client.json");

        assertThat(lastImport.plan(REALM_NAME)).isEmpty();
        List<ProtocolMapperRepresentation> mappers =
                client("client_with_mapper_without_protocol").getProtocolMappers();
        assertThat(mappers)
                .extracting(ProtocolMapperRepresentation::getName)
                .containsExactlyInAnyOrder("client_mapper_without_protocol", "other_client_mapper_without_protocol");
        assertThat(mappers)
                .extracting(ProtocolMapperRepresentation::getProtocol)
                .containsOnly(OPENID_CONNECT);
    }

    private RealmRepresentation export() {
        return keycloakProvider.getInstance().realm(REALM_NAME).partialExport(true, true);
    }

    private ClientScopeRepresentation clientScope(final String name) {
        return export().getClientScopes().stream()
                .filter(scope -> name.equals(scope.getName()))
                .findFirst()
                .orElseThrow();
    }

    private ClientRepresentation client(final String clientId) {
        return export().getClients().stream()
                .filter(client -> clientId.equals(client.getClientId()))
                .findFirst()
                .orElseThrow();
    }
}
