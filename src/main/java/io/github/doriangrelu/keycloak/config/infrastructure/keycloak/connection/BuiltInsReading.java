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

import io.github.doriangrelu.keycloak.config.application.definition.RealmNotFoundOnTargetException;
import io.github.doriangrelu.keycloak.config.domain.definition.Target;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.BuiltIns;
import io.github.doriangrelu.keycloak.config.domain.role.model.Role;
import io.github.doriangrelu.keycloak.config.infrastructure.keycloak.client.ClientKeycloakMapper;
import io.github.doriangrelu.keycloak.config.infrastructure.keycloak.role.RoleKeycloakMapper;
import jakarta.ws.rs.WebApplicationException;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;

/**
 * The clients and roles Keycloak creates by itself in a realm of the target. What counts as created by Keycloak is
 * decided by the import's own ownership rules ({@code Client.isOwnedByKeycloak}, {@code Role.isOwnedByKeycloak}), on
 * the elements read through the import's mappers: a hand-made element of the console is never taken, since the import
 * deletes it when the files do not declare it.
 */
final class BuiltInsReading {

    private final Target target;
    private final Keycloak keycloak;
    private final ClientKeycloakMapper clientMapper;
    private final RoleKeycloakMapper roleMapper;

    BuiltInsReading(
            final Target target,
            final Keycloak keycloak,
            final ClientKeycloakMapper clientMapper,
            final RoleKeycloakMapper roleMapper) {
        this.target = Objects.requireNonNull(target, "target");
        this.keycloak = Objects.requireNonNull(keycloak, "keycloak");
        this.clientMapper = Objects.requireNonNull(clientMapper, "clientMapper");
        this.roleMapper = Objects.requireNonNull(roleMapper, "roleMapper");
    }

    /**
     * @throws RealmNotFoundOnTargetException when the target has no such realm
     */
    BuiltIns read(final String realm) {
        RealmResource resource = existing(realm);
        Set<String> clientIds = new LinkedHashSet<>();
        Map<String, Set<String>> clientRoles = new LinkedHashMap<>();
        for (ClientRepresentation client : resource.clients().findAll()) {
            if (!this.clientMapper.toClient(client).isOwnedByKeycloak(realm)) {
                continue;
            }
            clientIds.add(client.getClientId());
            // every role of a client of Keycloak is taken, even one added by hand: the import never deletes it, as it
            // protects the client (Role.isOwnedByKeycloak), so offering it keeps the files the only truth
            Set<String> names = new LinkedHashSet<>();
            for (RoleRepresentation role :
                    resource.clients().get(client.getId()).roles().list(false)) {
                if (ownedByKeycloak(this.roleMapper.toRole(role, client.getClientId()), realm)) {
                    names.add(role.getName());
                }
            }
            if (!names.isEmpty()) {
                clientRoles.put(client.getClientId(), names);
            }
        }
        Set<String> realmRoles = new LinkedHashSet<>();
        for (RoleRepresentation role : resource.roles().list(false)) {
            if (ownedByKeycloak(this.roleMapper.toRole(role, null), realm)) {
                realmRoles.add(role.getName());
            }
        }
        return new BuiltIns(clientIds, realmRoles, clientRoles);
    }

    private static boolean ownedByKeycloak(final Role role, final String realm) {
        return role.isOwnedByKeycloak(realm);
    }

    /** The realm, once checked that the target has it. */
    private RealmResource existing(final String realm) {
        RealmResource resource = this.keycloak.realm(realm);
        try {
            resource.toRepresentation();
        } catch (WebApplicationException failure) {
            if (failure.getResponse() != null && failure.getResponse().getStatus() == 404) {
                throw new RealmNotFoundOnTargetException(realm, this.target);
            }
            throw failure;
        }
        return resource;
    }
}
