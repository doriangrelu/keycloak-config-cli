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
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Fix;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.RuleElement;
import java.util.List;
import java.util.Objects;

/**
 * What the rules say about one element of the files.
 *
 * @param origin where the element is written
 * @param element the kind of element
 * @param identifier the client id of a client, the name of a realm role, {@code <name> (client <clientId>)} for a
 *     client role, the path of a group, as written
 * @param fixes the findings, required first, then advice, then the values a placeholder keeps from checking
 */
public record ElementExamination(Origin origin, RuleElement element, String identifier, List<Fix> fixes) {

    public ElementExamination {
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(element, "element");
        Objects.requireNonNull(identifier, "identifier");
        fixes = List.copyOf(fixes);
    }
}
