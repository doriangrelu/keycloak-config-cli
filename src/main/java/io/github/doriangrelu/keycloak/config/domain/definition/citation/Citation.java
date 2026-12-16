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

import io.github.doriangrelu.keycloak.config.domain.definition.diff.ElementRef;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import java.util.Objects;
import java.util.Optional;

/**
 * A reference from an object of the files to an element of the realm.
 *
 * @param cited the element cited, with its identifiers as written
 * @param citing the object that cites it
 * @param key the key that holds the citation
 * @param written the text written
 * @param removal how to remove the citation, empty when it cannot be removed
 */
public record Citation(ElementRef cited, Citing citing, KeyPath key, String written, Optional<Removal> removal) {

    public Citation {
        Objects.requireNonNull(cited, "cited");
        Objects.requireNonNull(citing, "citing");
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(written, "written");
        Objects.requireNonNull(removal, "removal");
    }

    public boolean removable() {
        return this.removal.isPresent();
    }
}
