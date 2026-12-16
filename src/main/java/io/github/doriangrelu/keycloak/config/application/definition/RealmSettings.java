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

import io.github.doriangrelu.keycloak.config.domain.definition.WrittenValue;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Finding;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import java.util.List;

/**
 * The settings of a realm as its files write them (ADR-015), and what the rules of the realm say about them.
 *
 * @param settings one entry per key and value, in the order the keys first appear
 * @param findings the rules of the realm that its keys do not pass
 * @param unverifiable the rules of the realm that cannot be checked because of placeholders
 */
public record RealmSettings(List<Setting> settings, List<Finding> findings, List<Finding> unverifiable) {

    public RealmSettings {
        settings = List.copyOf(settings);
        findings = List.copyOf(findings);
        unverifiable = List.copyOf(unverifiable);
    }

    /**
     * A key with one of its values, masked as it may be shown.
     *
     * @param key the key, flattened to a leaf
     * @param value the value as written
     * @param files the files that write this value, in the order of reading
     */
    public record Setting(KeyPath key, WrittenValue value, List<String> files) {

        public Setting {
            files = List.copyOf(files);
        }
    }

    /** Whether the files give the key more than one value. */
    public boolean varies(final KeyPath key) {
        return this.settings.stream()
                        .filter(setting -> setting.key().equals(key))
                        .count()
                > 1;
    }
}
