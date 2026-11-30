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

/**
 * The element compared between Keycloak and the files: a client, a role (of the realm or of a client), a group or
 * the realm itself.
 */
public final class ElementRef {

    private final String label;

    private ElementRef(final String label) {
        this.label = label;
    }

    public static ElementRef client(final String clientId) {
        return new ElementRef("Client '" + clientId + "'");
    }

    public static ElementRef realmRole(final String name) {
        return new ElementRef("Role '" + name + "'");
    }

    public static ElementRef clientRole(final String clientId, final String name) {
        return new ElementRef("Role '" + name + "' of client '" + clientId + "'");
    }

    public static ElementRef group(final String path) {
        return new ElementRef("Group '" + path + "'");
    }

    public static ElementRef realm(final String realm) {
        return new ElementRef("Realm '" + realm + "'");
    }

    /** The beginning of the header of the output, such as {@code Client 'shop'}. */
    public String label() {
        return this.label;
    }

    @Override
    public String toString() {
        return this.label;
    }
}
