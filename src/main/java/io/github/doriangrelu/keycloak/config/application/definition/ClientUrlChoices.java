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

import io.github.doriangrelu.keycloak.config.domain.definition.ClientDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.Defined;
import io.github.doriangrelu.keycloak.config.domain.definition.RealmDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.SecretVariableNames;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * What the URL of an application is chosen from (ADR-013): the variables that start a URL of a client of the realm, a
 * new variable named after the client, or another value typed then.
 */
final class ClientUrlChoices {

    private static final String PLACEHOLDER_START = "{{";

    private ClientUrlChoices() {}

    /**
     * @param realmVariables the names of the variables of the realm, which the new variable does not take
     * @return the choices, in this order: the variables of the realm sorted by name, the new variable, then another
     *     value, whose value is empty
     */
    static List<Choice<Optional<TemplatedValue>>> of(
            final RealmDefinition realm, final Set<String> realmVariables, final TemplatedValue clientId) {
        List<Choice<Optional<TemplatedValue>>> choices = new ArrayList<>();
        for (String name : urlVariables(realm)) {
            choices.add(new Choice<>(Optional.of(placeholder(name)), "{{" + name + "}}", "a variable of the realm"));
        }
        TemplatedValue created = newVariable(realmVariables, clientId);
        choices.add(new Choice<>(Optional.of(created), created.raw(), "a new variable, given at import"));
        choices.add(new Choice<>(Optional.empty(), "Another value", "typed now: a URL, or a value with variables"));
        return List.copyOf(choices);
    }

    /** The variable named after the client, followed by a number when the name is a variable of the realm already. */
    static TemplatedValue newVariable(final Set<String> realmVariables, final TemplatedValue clientId) {
        return placeholder(SecretVariableNames.unique(SecretVariableNames.clientUrl(clientId.raw()), realmVariables));
    }

    /** The variables that start a URL of a client: {@code {{shopUrl}}/x} and {@code {{shopUrl:default}}} give shopUrl. */
    private static Set<String> urlVariables(final RealmDefinition realm) {
        Set<String> names = new TreeSet<>();
        realm.clients().stream()
                .map(Defined::definition)
                .flatMap(ClientUrlChoices::urlsOf)
                .filter(url -> url.raw().startsWith(PLACEHOLDER_START))
                .map(url -> url.variables().getFirst().name())
                .forEach(names::add);
        return names;
    }

    private static Stream<TemplatedValue> urlsOf(final ClientDefinition client) {
        return Stream.of(
                        client.urls().rootUrl().stream(),
                        client.urls().baseUrl().stream(),
                        client.redirectUris().stream(),
                        client.webOrigins().stream(),
                        client.urls().postLogoutRedirectUris().stream())
                .flatMap(stream -> stream);
    }

    private static TemplatedValue placeholder(final String name) {
        return TemplatedValue.of("{{" + name + "}}");
    }
}
