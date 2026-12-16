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

package io.github.doriangrelu.keycloak.config.domain.definition;

import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The keys of an element as written in its file.
 *
 * @param values the value of each key, in the order of the file
 */
public record WrittenKeys(Map<KeyPath, WrittenValue> values) {

    public WrittenKeys {
        values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }

    public static WrittenKeys empty() {
        return new WrittenKeys(Map.of());
    }
}
