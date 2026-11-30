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
import io.github.doriangrelu.keycloak.config.domain.definition.RealmDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ComparableKeys;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ElementDiff;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ElementRef;
import java.util.Map;
import java.util.Objects;

/**
 * Compares an element of the files of a realm with the same element on the connected target (US-008-05): the realm is
 * read once from the target, as a raw and a normalized document, and nothing is written, neither in the files nor on
 * the target. The values of the variables come from the command, the session, then {@code KCC_VAR_<name>}, then the
 * default value of the placeholder; nothing is asked and nothing is remembered. A key whose variable has no value is
 * not compared.
 */
public final class DiffElement {

    private final ResolveVariables variables;
    private final RealmDefinitions definitions;

    public DiffElement(final ResolveVariables variables, final RealmDefinitions definitions) {
        this.variables = Objects.requireNonNull(variables, "variables");
        this.definitions = Objects.requireNonNull(definitions, "definitions");
    }

    /**
     * The name of the realm of the folder on the target: its {@code realm} key, rendered with the values.
     *
     * @throws UnknownRealmFolderException when the folder is not a realm
     * @throws MissingVariableException when a placeholder of the name has neither a value nor a default value
     * @throws ElementNotFoundException when the files name no realm
     */
    public String realmName(final String folder, final Map<String, String> given, final VariableValues remembered) {
        return realmName(folder, this.variables.resolveWithoutQuestion(folder, given, remembered));
    }

    /**
     * Compares the element.
     *
     * @param ref the element as written in the files, or with its placeholders rendered; a realm is compared whatever
     *     its name
     * @param given the values given with the command, never remembered
     * @param remembered the values of the session, read only
     * @throws ElementNotFoundException when the files, or the realm of the target, do not hold the element
     * @throws MissingVariableException when the name of the realm, or the identifier of the element, has a
     *     placeholder without value
     * @throws RealmNotFoundOnTargetException when the target has no such realm
     * @throws KeycloakUnreachableException when Keycloak cannot be reached or does not answer in time
     * @throws KeycloakAuthenticationException when Keycloak refuses the account of the target
     */
    public ElementDiff diff(
            final String folder,
            final ElementRef ref,
            final Connection connection,
            final Map<String, String> given,
            final VariableValues remembered) {
        Objects.requireNonNull(ref, "ref");
        Objects.requireNonNull(connection, "connection");
        Objects.requireNonNull(given, "given");
        Objects.requireNonNull(remembered, "remembered");
        Map<String, String> values = this.variables.resolveWithoutQuestion(folder, given, remembered);
        String realm = realmName(folder, values);
        ComparableKeys files = this.definitions
                .comparableKeys(folder, ref, values)
                .orElseThrow(() -> ElementNotFoundException.notInTheFiles(ref, folder));
        ElementRef onTarget = rendered(ref, values);
        RealmSnapshot snapshot = connection.snapshot(realm);
        ComparableKeys raw = this.definitions
                .comparableKeys(snapshot.raw(), onTarget)
                .orElseThrow(() -> ElementNotFoundException.notOn(ref, connection.target()));
        // the normalization leaves out an element Keycloak sets by default: it then has nothing of its own
        ComparableKeys normalized = this.definitions
                .comparableKeys(snapshot.normalized(), onTarget)
                .orElseGet(() -> new ComparableKeys(Map.of()));
        return ElementDiff.compare(files, raw, normalized);
    }

    private String realmName(final String folder, final Map<String, String> values) {
        RealmDefinition definition =
                this.definitions.load(folder).orElseThrow(() -> new UnknownRealmFolderException(folder));
        TemplatedValue realm = definition.realm().orElseThrow(() -> ElementNotFoundException.noRealmName(folder));
        return rendered(realm.raw(), values);
    }

    /** The element as Keycloak names it: its identifiers rendered with the values. */
    private static ElementRef rendered(final ElementRef ref, final Map<String, String> values) {
        String id = rendered(ref.id(), values);
        return switch (ref.kind()) {
            case CLIENT -> ElementRef.client(id);
            case REALM_ROLE -> ElementRef.realmRole(id);
            case CLIENT_ROLE -> ElementRef.clientRole(rendered(ref.clientId().orElseThrow(), values), id);
            case GROUP -> ElementRef.group(id);
            case REALM -> ref;
        };
    }

    /**
     * @throws MissingVariableException when a placeholder has neither a value nor a default value
     */
    private static String rendered(final String written, final Map<String, String> values) {
        TemplatedValue value = TemplatedValue.of(written);
        value.variables().stream()
                .filter(variable -> !values.containsKey(variable.name())
                        && variable.defaultValue().isEmpty())
                .findFirst()
                .ifPresent(variable -> {
                    throw new MissingVariableException(variable.name());
                });
        return value.rendered(values);
    }
}
