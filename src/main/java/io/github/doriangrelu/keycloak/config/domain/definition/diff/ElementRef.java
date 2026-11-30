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

package io.github.doriangrelu.keycloak.config.domain.definition.diff;

import java.util.Objects;
import java.util.Optional;

/**
 * The element compared between Keycloak and the files: a client, a role (of the realm or of a client), a group or
 * the realm itself.
 */
public final class ElementRef {

    /** The kind of element. */
    public enum Kind {
        CLIENT,
        REALM_ROLE,
        CLIENT_ROLE,
        GROUP,
        REALM
    }

    private final Kind kind;
    private final String id;
    private final Optional<String> clientId;
    private final String label;

    private ElementRef(final Kind kind, final String id, final Optional<String> clientId, final String label) {
        this.kind = kind;
        this.id = Objects.requireNonNull(id, "id");
        this.clientId = clientId;
        this.label = label;
    }

    public static ElementRef client(final String clientId) {
        return new ElementRef(Kind.CLIENT, clientId, Optional.empty(), "Client '" + clientId + "'");
    }

    public static ElementRef realmRole(final String name) {
        return new ElementRef(Kind.REALM_ROLE, name, Optional.empty(), "Role '" + name + "'");
    }

    public static ElementRef clientRole(final String clientId, final String name) {
        return new ElementRef(
                Kind.CLIENT_ROLE,
                name,
                Optional.of(Objects.requireNonNull(clientId, "clientId")),
                "Role '" + name + "' of client '" + clientId + "'");
    }

    public static ElementRef group(final String path) {
        return new ElementRef(Kind.GROUP, path, Optional.empty(), "Group '" + path + "'");
    }

    public static ElementRef realm(final String realm) {
        return new ElementRef(Kind.REALM, realm, Optional.empty(), "Realm '" + realm + "'");
    }

    public Kind kind() {
        return this.kind;
    }

    /** The identifier of the element: the id of a client, the name of a role or a realm, the path of a group. */
    public String id() {
        return this.id;
    }

    /** The id of the client of a client role; empty for any other element. */
    public Optional<String> clientId() {
        return this.clientId;
    }

    /** The beginning of the header of the output, such as {@code Client 'shop'}. */
    public String label() {
        return this.label;
    }

    @Override
    public boolean equals(final Object other) {
        return other instanceof ElementRef that
                && this.kind == that.kind
                && this.id.equals(that.id)
                && this.clientId.equals(that.clientId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.kind, this.id, this.clientId);
    }

    @Override
    public String toString() {
        return this.label;
    }
}
