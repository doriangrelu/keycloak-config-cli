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

import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.WrittenValue;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citation;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Mention;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ElementRef;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Finding;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import java.util.List;
import java.util.Objects;

/**
 * The detail of an element of a realm, read from its files only, its values as written and its secrets masked.
 *
 * @param element the element, with its identifiers as written
 * @param origins every position where it is written, in the order of the files
 * @param fields its fields in the words of the shell, the absent ones left out
 * @param otherKeys the keys written that no field shows, in the order of the file, their secrets masked
 * @param usedBy the citations of the element (and, for a client, of its roles)
 * @param possiblyUsedBy the citations that may cite it, a placeholder standing for any text
 * @param mentions the free texts of {@code authorizationSettings} that may name it
 * @param findings the non-conformities to the rules, the required ones first
 * @param unverifiable the rules a placeholder keeps from checking
 */
public record ElementDetail(
        ElementRef element,
        List<Origin> origins,
        List<Shown> fields,
        List<OtherKey> otherKeys,
        List<Citation> usedBy,
        List<Citation> possiblyUsedBy,
        List<Mention> mentions,
        List<Finding> findings,
        List<Finding> unverifiable) {

    /**
     * A value shown, with its label.
     *
     * @param label the name of a field, or the key of another key
     * @param value the value as written, its secrets masked
     */
    public record Shown(String label, WrittenValue value) {
        public Shown {
            Objects.requireNonNull(label, "label");
            Objects.requireNonNull(value, "value");
        }
    }

    /**
     * A key written that no field shows, with its value.
     *
     * @param key the key, its segments as written
     * @param value the value as written, its secrets masked
     */
    public record OtherKey(KeyPath key, WrittenValue value) {
        public OtherKey {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(value, "value");
        }
    }

    public ElementDetail {
        Objects.requireNonNull(element, "element");
        origins = List.copyOf(origins);
        fields = List.copyOf(fields);
        otherKeys = List.copyOf(otherKeys);
        usedBy = List.copyOf(usedBy);
        possiblyUsedBy = List.copyOf(possiblyUsedBy);
        mentions = List.copyOf(mentions);
        findings = List.copyOf(findings);
        unverifiable = List.copyOf(unverifiable);
    }
}
