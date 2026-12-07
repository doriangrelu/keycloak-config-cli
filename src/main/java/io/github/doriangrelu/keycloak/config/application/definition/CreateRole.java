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

import io.github.doriangrelu.keycloak.config.application.definition.port.Questions;
import io.github.doriangrelu.keycloak.config.application.definition.port.RealmDefinitions;
import io.github.doriangrelu.keycloak.config.domain.definition.ClientDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.Defined;
import io.github.doriangrelu.keycloak.config.domain.definition.RealmDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.RoleDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Creates a realm role or a client role by guided questions (ADR-008). Only the clients defined in the folder are
 * offered: the clients Keycloak creates itself are not, even when the files define them.
 */
public final class CreateRole {

    private final RealmDefinitions definitions;
    private final SaveElement saveElement;
    private final RuleBook rules;

    public CreateRole(final RealmDefinitions definitions, final SaveElement saveElement, final RuleBook rules) {
        this.definitions = Objects.requireNonNull(definitions, "definitions");
        this.saveElement = Objects.requireNonNull(saveElement, "saveElement");
        this.rules = Objects.requireNonNull(rules, "rules");
    }

    /**
     * Like {@link #create(String, RoleAnswers, Questions, DeclarationWarning)}, with the general warning of a first
     * declaration.
     */
    public SaveResult create(final String folder, final RoleAnswers given, final Questions questions) {
        return create(folder, given, questions, DeclarationWarning.OFFLINE);
    }

    /**
     * @param given the answers already given, which are not asked
     * @param warning what the first element of its type is confirmed with
     * @return the file written, with what the rules say about the role
     * @throws UnknownRealmFolderException when the folder is not a realm of the shell
     * @throws UnknownClientException when the given client is not defined in the folder
     * @throws BuiltInClientException when the given client is created by Keycloak
     * @throws RoleExistsException when the given name is taken at the same place
     * @throws FirstDeclarationException when the role is the first of its place and this is not confirmed
     * @throws RuleViolationException when the role fails a required rule: nothing is written
     * @throws MissingAnswerException when an answer is missing and cannot be asked
     */
    public SaveResult create(
            final String folder, final RoleAnswers given, final Questions questions, final DeclarationWarning warning) {
        RealmDefinition realm =
                this.definitions.load(folder).orElseThrow(() -> new UnknownRealmFolderException(folder));
        Optional<TemplatedValue> client = owner(realm, given, questions);
        TemplatedValue name = name(realm, client, given, questions);
        Optional<TemplatedValue> description =
                given.description().or(() -> questions.askOptionalValue("Description", Optional.empty()));
        RoleDefinition role = new RoleDefinition(name, client, description);
        return this.saveElement.saveNew(folder, realm, role, given.declareType(), questions, warning);
    }

    private Optional<TemplatedValue> owner(
            final RealmDefinition realm, final RoleAnswers given, final Questions questions) {
        if (given.client().isPresent()) {
            String clientId = given.client().get().raw();
            if (builtIn(clientId, questions)) {
                throw new BuiltInClientException(clientId);
            }
            return Optional.of(realm.client(clientId)
                    .orElseThrow(() -> new UnknownClientException(clientId))
                    .definition()
                    .clientId());
        }
        List<Defined<ClientDefinition>> offered = realm.clients().stream()
                .filter(defined -> !builtIn(defined.definition().clientId().raw(), questions))
                .toList();
        if (offered.isEmpty()) {
            return Optional.empty();
        }
        List<Choice<Optional<TemplatedValue>>> choices = new ArrayList<>();
        choices.add(new Choice<>(Optional.empty(), "The realm", "a role every client can give"));
        offered.forEach(defined -> choices.add(new Choice<>(
                Optional.of(defined.definition().clientId()),
                "Client '" + defined.definition().clientId().raw() + "'",
                "a role of this client")));
        return questions.choose("Role of", choices, Optional.of(Optional.empty()));
    }

    private boolean builtIn(final String clientId, final Questions questions) {
        return this.rules.builtIns(questions::tell).clientIds().contains(clientId);
    }

    private static TemplatedValue name(
            final RealmDefinition realm,
            final Optional<TemplatedValue> client,
            final RoleAnswers given,
            final Questions questions) {
        if (given.name().isPresent()) {
            TemplatedValue name = given.name().get();
            if (taken(realm, client, name)) {
                throw new RoleExistsException(name.raw());
            }
            return name;
        }
        while (true) {
            TemplatedValue name = questions.askValue("Name", Optional.empty());
            if (!taken(realm, client, name)) {
                return name;
            }
            questions.tell(new RoleExistsException(name.raw()).getMessage());
        }
    }

    private static boolean taken(
            final RealmDefinition realm, final Optional<TemplatedValue> client, final TemplatedValue name) {
        return realm.roles().stream()
                .map(defined -> defined.definition())
                .anyMatch(role -> role.name().raw().equals(name.raw())
                        && role.clientId().map(TemplatedValue::raw).equals(client.map(TemplatedValue::raw)));
    }
}
