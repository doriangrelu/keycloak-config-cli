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

import io.github.doriangrelu.keycloak.config.domain.definition.KeyTarget;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyChange;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Severity;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The fix of one rule finding, as it is written: in each copy of an element, or in each file that holds a key of the
 * realm.
 *
 * @param identifier the identifier of the element as {@link ElementExamination} gives it, {@code realm} for the realm
 * @param ruleId the rule the fix makes pass
 * @param severity the severity of the rule
 * @param changes the changes of the keys, none of them leaving its key as it is
 * @param writes the changes written in each target, in order
 * @param typeChange the application type of a client before and after the fix, when the fix changes it
 */
public record PlannedFix(
        String identifier,
        String ruleId,
        Severity severity,
        List<KeyChange> changes,
        Map<KeyTarget, List<KeyChange>> writes,
        Optional<TypeChange> typeChange) {

    public PlannedFix {
        Objects.requireNonNull(identifier, "identifier");
        Objects.requireNonNull(ruleId, "ruleId");
        Objects.requireNonNull(severity, "severity");
        Objects.requireNonNull(typeChange, "typeChange");
        changes = List.copyOf(changes);
        Map<KeyTarget, List<KeyChange>> copy = new LinkedHashMap<>();
        writes.forEach((target, keys) -> copy.put(target, List.copyOf(keys)));
        writes = java.util.Collections.unmodifiableMap(copy);
    }

    /** The files the fix writes, each once, sorted by name. */
    public List<String> files() {
        return this.writes.keySet().stream()
                .map(KeyTarget::file)
                .distinct()
                .sorted()
                .toList();
    }
}
