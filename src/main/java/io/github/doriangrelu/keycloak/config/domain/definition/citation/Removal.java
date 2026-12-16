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

import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import java.util.Objects;
import java.util.Optional;

/** What removes a citation from the files. */
public sealed interface Removal {

    /**
     * The object is removed from its list.
     *
     * @param object where the object is written
     */
    record Entry(Origin object) implements Removal {
        public Entry {
            Objects.requireNonNull(object, "object");
        }
    }

    /**
     * A key is removed.
     *
     * @param file the file of the key
     * @param holder the object holding the key, empty for the root of the file
     * @param key the key
     */
    record Key(String file, Optional<Origin> holder, KeyPath key) implements Removal {
        public Key {
            Objects.requireNonNull(file, "file");
            Objects.requireNonNull(holder, "holder");
            Objects.requireNonNull(key, "key");
        }
    }

    /**
     * A value is removed from a key, in all its occurrences.
     *
     * @param file the file of the key
     * @param holder the object holding the key, empty for the root of the file
     * @param key the key
     * @param value the value to remove
     */
    record Value(String file, Optional<Origin> holder, KeyPath key, String value) implements Removal {
        public Value {
            Objects.requireNonNull(file, "file");
            Objects.requireNonNull(holder, "holder");
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(value, "value");
        }
    }
}
