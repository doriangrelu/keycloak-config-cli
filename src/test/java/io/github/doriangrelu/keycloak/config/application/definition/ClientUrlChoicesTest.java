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

import static org.assertj.core.api.Assertions.assertThat;

import io.github.doriangrelu.keycloak.config.domain.definition.ApplicationType;
import io.github.doriangrelu.keycloak.config.domain.definition.ClientDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.ClientUrls;
import io.github.doriangrelu.keycloak.config.domain.definition.Defined;
import io.github.doriangrelu.keycloak.config.domain.definition.ElementType;
import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.RealmDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ClientUrlChoicesTest {

    private static final TemplatedValue SHOP_WEB = TemplatedValue.of("shop-web");

    private static TemplatedValue value(final String raw) {
        return TemplatedValue.of(raw);
    }

    private static RealmDefinition realm(final ClientDefinition... clients) {
        return new RealmDefinition(
                "demo",
                Optional.empty(),
                java.util.Arrays.stream(clients)
                        .map(client -> new Defined<>(client, new Origin("20-clients.yaml", 3)))
                        .toList(),
                List.of(),
                List.of(),
                Set.of(ElementType.CLIENT),
                List.of());
    }

    private static ClientDefinition client(
            final String id,
            final List<TemplatedValue> redirectUris,
            final List<TemplatedValue> webOrigins,
            final ClientUrls urls) {
        return new ClientDefinition(
                value(id),
                Optional.empty(),
                Optional.empty(),
                ApplicationType.SPA,
                redirectUris,
                webOrigins,
                Map.of(),
                Optional.empty(),
                urls);
    }

    private static List<String> labels(final List<Choice<Optional<TemplatedValue>>> choices) {
        return choices.stream().map(Choice::label).toList();
    }

    @Test
    void theVariablesThatStartAnUrlOfTheRealmAreProposedSortedThenTheNewVariableThenAnotherValue() {
        ClientDefinition shop = client(
                "shop",
                List.of(value("{{shopUrl:https://shop.example.org}}/*")),
                List.of(value("{{apiUrl}}")),
                new ClientUrls(
                        Optional.of(value("{{shopUrl}}")),
                        Optional.of(value("{{zUrl}}/")),
                        Optional.empty(),
                        List.of(value("{{logoutUrl}}/*"), value("https://example.org/{{middle}}")),
                        Optional.empty(),
                        Optional.empty()));

        List<Choice<Optional<TemplatedValue>>> choices =
                ClientUrlChoices.of(realm(shop), Set.of("shopUrl", "apiUrl", "zUrl", "logoutUrl", "middle"), SHOP_WEB);

        assertThat(labels(choices))
                .containsExactly(
                        "{{apiUrl}}", "{{logoutUrl}}", "{{shopUrl}}", "{{zUrl}}", "{{shopWebUrl}}", "Another value");
        assertThat(choices.getFirst().value()).contains(value("{{apiUrl}}"));
        assertThat(choices.getFirst().explanation()).isEqualTo("a variable of the realm");
        assertThat(choices.get(4).value()).contains(value("{{shopWebUrl}}"));
        assertThat(choices.get(4).explanation()).isEqualTo("a new variable, given at import");
        assertThat(choices.getLast().value()).isEmpty();
        assertThat(choices.getLast().explanation()).isEqualTo("typed now: a URL, or a value with variables");
    }

    @Test
    void aRealmWithoutUrlVariablesProposesTheNewVariableAndAnotherValue() {
        ClientDefinition plain =
                client("plain", List.of(value("https://plain.example.org/*")), List.of(), ClientUrls.none());

        assertThat(labels(ClientUrlChoices.of(realm(plain), Set.of("env"), SHOP_WEB)))
                .containsExactly("{{shopWebUrl}}", "Another value");
    }

    @Test
    void theNewVariableTakesANumberWhenItsNameIsTaken() {
        assertThat(ClientUrlChoices.newVariable(Set.of("shopWebUrl"), SHOP_WEB)).isEqualTo(value("{{shopWebUrl2}}"));
        assertThat(ClientUrlChoices.newVariable(Set.of(), SHOP_WEB)).isEqualTo(value("{{shopWebUrl}}"));
    }
}
