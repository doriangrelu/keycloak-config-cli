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

package io.github.doriangrelu.keycloak.config.domain.definition.rules;

import java.util.Objects;
import java.util.Optional;

/**
 * A key of an element set or removed: part of the fix of a rule.
 *
 * @param key the key changed
 * @param before the value the element writes, empty when the key is absent
 * @param after the value the key takes, empty when the key is removed
 */
public record KeyChange(KeyPath key, Optional<KeyValue> before, Optional<KeyValue> after) {

    public KeyChange {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(before, "before");
        Objects.requireNonNull(after, "after");
    }

    /** The key takes a value. */
    public static KeyChange set(final KeyPath key, final Optional<KeyValue> before, final KeyValue after) {
        return new KeyChange(key, before, Optional.of(after));
    }

    /** The key is removed. */
    public static KeyChange remove(final KeyPath key, final KeyValue before) {
        return new KeyChange(key, Optional.of(before), Optional.empty());
    }
}
