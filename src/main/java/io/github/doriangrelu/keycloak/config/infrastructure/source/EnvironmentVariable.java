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

package io.github.doriangrelu.keycloak.config.infrastructure.source;

import io.github.doriangrelu.keycloak.config.application.definition.ResolveVariables;
import io.github.doriangrelu.keycloak.config.application.importation.InvalidImportException;
import io.github.doriangrelu.keycloak.config.domain.environment.EnvironmentSelection;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * The Mustache variable that holds the environment of the import (<code>import.environment.variable</code>, ADR-012).
 * Its value comes from <code>import.mustache.variables</code>, else from the environment variable
 * <code>KCC_VAR_&lt;name&gt;</code>, like any other Mustache variable.
 */
public final class EnvironmentVariable {

    private final String name;
    private final Map<String, String> variables;
    private final Function<String, Optional<String>> environment;

    /**
     * @param name name of the variable
     * @param variables the Mustache variables of the import
     * @param environment looks an environment variable up by its full name
     */
    public EnvironmentVariable(
            final String name,
            final Map<String, String> variables,
            final Function<String, Optional<String>> environment) {
        this.name = Objects.requireNonNull(name, "name");
        this.variables = Map.copyOf(Objects.requireNonNull(variables, "variables"));
        this.environment = Objects.requireNonNull(environment, "environment");
    }

    /**
     * @throws InvalidImportException when the variable has no value or an empty one
     */
    public EnvironmentSelection selection() {
        String value = this.variables.get(this.name);
        if (value == null) {
            value = this.environment
                    .apply(ResolveVariables.ENVIRONMENT_PREFIX + this.name)
                    .orElse(null);
        }
        if (value == null || value.isBlank()) {
            throw new InvalidImportException("The environment is given by the variable '" + this.name
                    + "' (import.environment.variable), which has no value: set import.mustache.variables." + this.name
                    + " or " + ResolveVariables.ENVIRONMENT_PREFIX + this.name);
        }
        return new EnvironmentSelection(value);
    }
}
