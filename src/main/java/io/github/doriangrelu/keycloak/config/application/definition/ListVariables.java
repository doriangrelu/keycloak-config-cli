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

import io.github.doriangrelu.keycloak.config.application.definition.port.RealmDefinitions;
import io.github.doriangrelu.keycloak.config.domain.definition.ElementDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.VariableUse;
import io.github.doriangrelu.keycloak.config.domain.definition.Variables;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/** Lists the variables of a realm, with their default values and the files that use them. */
public final class ListVariables {

    private final RealmDefinitions definitions;

    public ListVariables(final RealmDefinitions definitions) {
        this.definitions = Objects.requireNonNull(definitions, "definitions");
    }

    /**
     * @return the variables, sorted by name
     * @throws UnknownRealmFolderException when the folder is not a realm
     */
    public List<VariableUse> list(final String folder) {
        if (this.definitions.load(folder).isEmpty()) {
            throw new UnknownRealmFolderException(folder);
        }
        return Variables.of(this.definitions.sources(folder));
    }

    /**
     * The variables of the files the predicate keeps, by file name.
     *
     * @return the variables, sorted by name
     * @throws UnknownRealmFolderException when the folder is not a realm
     */
    public List<VariableUse> list(final String folder, final Predicate<String> file) {
        if (this.definitions.load(folder).isEmpty()) {
            throw new UnknownRealmFolderException(folder);
        }
        return Variables.of(kept(this.definitions.sources(folder), file));
    }

    /**
     * The variables of a realm once the element is written in its file, nothing being written.
     *
     * @return the variables, sorted by name
     * @throws UnknownRealmFolderException when the folder is not a realm
     */
    public List<VariableUse> listWith(final String folder, final ElementDefinition element) {
        if (this.definitions.load(folder).isEmpty()) {
            throw new UnknownRealmFolderException(folder);
        }
        return Variables.of(this.definitions.sourcesWith(folder, element));
    }

    /** Like {@link #listWith(String, ElementDefinition)}, for the files the predicate keeps. */
    public List<VariableUse> listWith(
            final String folder, final ElementDefinition element, final Predicate<String> file) {
        if (this.definitions.load(folder).isEmpty()) {
            throw new UnknownRealmFolderException(folder);
        }
        return Variables.of(kept(this.definitions.sourcesWith(folder, element), file));
    }

    private static Map<String, String> kept(final Map<String, String> sources, final Predicate<String> file) {
        Map<String, String> kept = new LinkedHashMap<>();
        sources.forEach((name, content) -> {
            if (file.test(name)) {
                kept.put(name, content);
            }
        });
        return kept;
    }
}
