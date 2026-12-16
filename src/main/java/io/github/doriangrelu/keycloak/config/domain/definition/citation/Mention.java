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

import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import java.util.Objects;

/**
 * A free text of {@code authorizationSettings} that may name an element.
 *
 * @param citing the object holding the text
 * @param key the key of the text
 * @param text the text as written
 */
public record Mention(Citing citing, KeyPath key, String text) {

    public Mention {
        Objects.requireNonNull(citing, "citing");
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(text, "text");
    }
}
