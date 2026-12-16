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

import io.github.doriangrelu.keycloak.config.domain.definition.rules.Disablement;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Fix;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Outcome;
import java.util.List;
import java.util.stream.Stream;

/**
 * Every rule finding of a realm, with the correction of each.
 *
 * @param disabled the rules the organisation switched off, with the reason
 * @param realm the findings of the realm itself
 * @param elements the elements that have a finding or a value a placeholder keeps from checking, in the order of the
 *     files
 */
public record RealmExamination(List<Disablement> disabled, List<Fix> realm, List<ElementExamination> elements) {

    public RealmExamination {
        disabled = List.copyOf(disabled);
        realm = List.copyOf(realm);
        elements = List.copyOf(elements);
    }

    private Stream<Fix> all() {
        return Stream.concat(this.realm.stream(), this.elements.stream().flatMap(element -> element.fixes().stream()));
    }

    /** The non-conformities, which leaves out the values a placeholder keeps from checking. */
    public int failures() {
        return (int)
                all().filter(fix -> fix.finding().outcome() == Outcome.FAILED).count();
    }

    /** The non-conformities a correction makes pass. */
    public int fixable() {
        return (int) all().filter(Fix::fixable).count();
    }
}
