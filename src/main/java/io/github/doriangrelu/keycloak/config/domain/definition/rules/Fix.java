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

import java.util.List;
import java.util.Objects;

/**
 * A non-conformity of an element and the change that corrects it.
 *
 * @param finding the rule the element does not pass or cannot be checked against
 * @param changes the keys to set or remove so that the element passes; empty when it can only be fixed by hand
 */
public record Fix(Finding finding, List<KeyChange> changes) {

    public Fix {
        Objects.requireNonNull(finding, "finding");
        changes = List.copyOf(changes);
    }

    /** Whether the finding is a failure with a correction that makes the rule pass. */
    public boolean fixable() {
        return this.finding.outcome() == Outcome.FAILED && !this.changes.isEmpty();
    }
}
