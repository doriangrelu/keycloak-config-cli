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

package io.github.doriangrelu.keycloak.config.application.definition;

import java.util.Objects;

/**
 * A realm of a target as two JSON import documents, both with their secrets replaced by placeholders
 * ({@code {{shopSecret}}}): never a secret value, never a mask.
 *
 * @param normalized the document {@code realm extract} writes, without users: what is configured in Keycloak
 * @param raw the partial export in the import format, not normalized: Keycloak's defaults stay, to compare a key of the
 *     files with the real value
 */
public record RealmSnapshot(String normalized, String raw) {

    public RealmSnapshot {
        Objects.requireNonNull(normalized, "normalized");
        Objects.requireNonNull(raw, "raw");
    }

    /** Without the documents. */
    @Override
    public String toString() {
        return "RealmSnapshot[normalized=" + this.normalized.length() + " chars, raw=" + this.raw.length() + " chars]";
    }
}
