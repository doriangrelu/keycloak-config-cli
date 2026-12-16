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
import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.RealmDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.RoleDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.BuiltIns;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.ElementKeys;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Fix;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.RealmContext;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.RuleElement;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.RuleEngine;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/** Examines every rule finding of a realm as it is, with the correction of each (ADR-015). */
public final class CheckRealm {

    private record Known(RuleElement element, String identifier) {}

    private final RealmDefinitions definitions;
    private final RuleBook rules;

    public CheckRealm(final RealmDefinitions definitions, final RuleBook rules) {
        this.definitions = Objects.requireNonNull(definitions, "definitions");
        this.rules = Objects.requireNonNull(rules, "rules");
    }

    /**
     * Reads the files only, even when the realm is read-only. Tells through {@code warnings} what the user must know
     * about the roles and clients Keycloak creates.
     *
     * @throws UnknownRealmFolderException when no folder has this name
     */
    public RealmExamination check(final String folder, final Consumer<String> warnings) {
        RealmDefinition realm =
                this.definitions.load(folder).orElseThrow(() -> new UnknownRealmFolderException(folder));
        RuleEngine engine = this.rules.engine();
        BuiltIns builtIns = this.rules.builtIns(warnings);
        Map<Origin, Known> known = new LinkedHashMap<>();
        realm.clients()
                .forEach(defined -> known.put(
                        defined.origin(),
                        new Known(
                                RuleElement.CLIENT,
                                defined.definition().clientId().raw())));
        realm.roles()
                .forEach(defined ->
                        known.put(defined.origin(), new Known(RuleElement.ROLE, roleIdentifier(defined.definition()))));
        realm.groups()
                .forEach(defined -> known.put(
                        defined.origin(),
                        new Known(RuleElement.GROUP, defined.definition().path())));
        List<ElementExamination> elements = new ArrayList<>();
        for (Map.Entry<Origin, ElementKeys> entry :
                this.definitions.elementKeys(folder).entrySet()) {
            Known element = known.get(entry.getKey());
            if (element == null) {
                continue;
            }
            List<Fix> fixes = engine.examine(
                    element.element(),
                    entry.getValue(),
                    new RealmContext(realm, Optional.of(entry.getKey()), builtIns));
            if (!fixes.isEmpty()) {
                elements.add(new ElementExamination(entry.getKey(), element.element(), element.identifier(), fixes));
            }
        }
        List<Fix> realmFixes = engine.examine(
                RuleElement.REALM,
                this.definitions.realmKeys(folder),
                new RealmContext(realm, Optional.empty(), builtIns));
        return new RealmExamination(this.rules.rules().disablements(), realmFixes, elements);
    }

    private static String roleIdentifier(final RoleDefinition role) {
        return role.clientId()
                .map(clientId -> role.name().raw() + " (client " + clientId.raw() + ")")
                .orElse(role.name().raw());
    }
}
