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

import io.github.doriangrelu.keycloak.config.domain.definition.rules.Finding;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Severity;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * The findings a fix command deals with: the fixes and the findings to fix by hand alike.
 *
 * @param severity the only severity kept; empty for both
 * @param ruleIds the only rules kept; empty for every rule
 */
public record FixFilter(Optional<Severity> severity, Set<String> ruleIds) {

    public FixFilter {
        Objects.requireNonNull(severity, "severity");
        ruleIds = Set.copyOf(ruleIds);
    }

    /** Every finding. */
    public static FixFilter all() {
        return new FixFilter(Optional.empty(), Set.of());
    }

    /**
     * The severity written exactly as an option takes it.
     *
     * @throws UnknownSeverityException when the text is neither {@code required} nor {@code advice}
     */
    public static Severity severityOf(final String text) {
        for (Severity severity : Severity.values()) {
            if (severity.name().toLowerCase(Locale.ROOT).equals(text)) {
                return severity;
            }
        }
        throw new UnknownSeverityException(text);
    }

    /** Whether the filter keeps the finding. */
    public boolean keeps(final Finding finding) {
        return this.severity.map(kept -> kept == finding.severity()).orElse(true)
                && (this.ruleIds.isEmpty() || this.ruleIds.contains(finding.ruleId()));
    }
}
