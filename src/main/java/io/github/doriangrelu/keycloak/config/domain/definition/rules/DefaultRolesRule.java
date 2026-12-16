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

import io.github.doriangrelu.keycloak.config.domain.definition.DefaultRole;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The default role of the realm must not give {@code offline_access} or {@code uma_authorization} to every user. Only
 * what the files write is checked: a role without {@code composites.realm} keeps what Keycloak holds.
 */
public final class DefaultRolesRule implements Rule {

    public static final String ID = "realm.default-roles.no-offline-access";

    private static final String PREFIX = "default-roles-";
    private static final KeyPath NAME = KeyPath.parse("name");
    private static final KeyPath CLIENT = KeyPath.parse("client");
    private static final KeyPath REALM_COMPOSITES = KeyPath.parse("composites.realm");
    private static final Set<String> FORBIDDEN = Set.of("offline_access", "uma_authorization");

    @Override
    public String id() {
        return ID;
    }

    @Override
    public RuleElement element() {
        return RuleElement.ROLE;
    }

    @Override
    public Severity severity() {
        return Severity.ADVICE;
    }

    @Override
    public String message() {
        return "The default role of the realm gives offline_access or uma_authorization to every user: remove them"
                + " from its composites.";
    }

    @Override
    public boolean appliesTo(final ElementKeys keys) {
        return keys.get(CLIENT).isEmpty()
                && keys.get(NAME).orElse(null) instanceof KeyValue.Scalar scalar
                && scalar.value().raw().startsWith(PREFIX);
    }

    @Override
    public Outcome check(final ElementKeys keys, final RealmContext context) {
        TemplatedValue name = ((KeyValue.Scalar) keys.get(NAME).orElseThrow()).value();
        Optional<TemplatedValue> realm = context.realm().realm();
        if (name.isTemplated() || realm.isEmpty() || realm.get().isTemplated()) {
            return Outcome.UNVERIFIABLE;
        }
        if (!name.raw().equals(DefaultRole.nameOf(realm.get().raw()))) {
            return Outcome.PASSED;
        }
        if (!(keys.get(REALM_COMPOSITES).orElse(null) instanceof KeyValue.Listed listed)) {
            return Outcome.PASSED;
        }
        boolean unverifiable = false;
        for (TemplatedValue composite : listed.values()) {
            if (composite.isTemplated()) {
                unverifiable = true;
            } else if (FORBIDDEN.contains(composite.raw())) {
                return Outcome.FAILED;
            }
        }
        return unverifiable ? Outcome.UNVERIFIABLE : Outcome.PASSED;
    }

    /** Removes {@code offline_access} and {@code uma_authorization} from the realm composites; the others are kept, in order. */
    @Override
    public List<KeyChange> fixes(final ElementKeys keys) {
        if (!(keys.get(REALM_COMPOSITES).orElse(null) instanceof KeyValue.Listed listed)) {
            return List.of();
        }
        List<TemplatedValue> kept = listed.values().stream()
                .filter(composite -> composite.isTemplated() || !FORBIDDEN.contains(composite.raw()))
                .toList();
        if (kept.size() == listed.values().size()) {
            return List.of();
        }
        return List.of(KeyChange.set(REALM_COMPOSITES, Optional.of(listed), new KeyValue.Listed(kept)));
    }
}
