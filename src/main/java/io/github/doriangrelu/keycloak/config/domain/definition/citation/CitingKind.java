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

package io.github.doriangrelu.keycloak.config.domain.definition.citation;

/** The kind of object that cites an element of a realm. */
public enum CitingKind {
    GROUP("group"),
    ROLE("role"),
    USER("user"),
    SCOPE_MAPPING("scope mapping"),
    CLIENT_SCOPE_MAPPING("client scope mapping"),
    DEFAULT_GROUPS("default groups"),
    IDENTITY_PROVIDER_MAPPER("identity provider mapper"),
    CLIENT("client");

    private final String label;

    CitingKind(final String label) {
        this.label = label;
    }

    /** The kind in the words of the output, such as {@code scope mapping}. */
    public String label() {
        return this.label;
    }
}
