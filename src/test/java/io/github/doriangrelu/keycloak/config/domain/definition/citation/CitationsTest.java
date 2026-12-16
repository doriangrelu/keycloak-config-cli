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

package io.github.doriangrelu.keycloak.config.domain.definition.citation;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.WrittenKeys;
import io.github.doriangrelu.keycloak.config.domain.definition.WrittenValue;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ElementRef;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class CitationsTest {

    private static final Citing CITING = new Citing(CitingKind.GROUP, "/a", new Origin("g.yaml", 3));

    private static Citation roleCitation(final String id, final Optional<String> clientId) {
        ElementRef cited = clientId.isPresent() ? ElementRef.clientRole(clientId.get(), id) : ElementRef.realmRole(id);
        return new Citation(cited, CITING, KeyPath.parse("realmRoles"), id, Optional.empty());
    }

    @Test
    void ofKeepsExactMatchesOnly() {
        Citation exact = roleCitation("{{env}}-admin", Optional.empty());
        Citation other = roleCitation("qua-admin", Optional.empty());
        Citations citations = new Citations(List.of(exact, other), List.of());

        assertThat(citations.of(ElementRef.realmRole("{{env}}-admin"))).containsExactly(exact);
    }

    @Test
    void possiblyKeepsTheOtherCompatibleOnes() {
        Citation exact = roleCitation("{{env}}-admin", Optional.empty());
        Citation compatible = roleCitation("{{app}}", Optional.empty());
        Citation incompatible = roleCitation("viewer", Optional.empty());
        Citations citations = new Citations(List.of(exact, compatible, incompatible), List.of());

        assertThat(citations.possibly(ElementRef.realmRole("{{env}}-admin"))).containsExactly(compatible);
        assertThat(citations.possibly(ElementRef.realmRole("qua-admin"))).containsExactly(exact, compatible);
    }

    @Test
    void aRoleOfAnotherOwnerIsNeverCited() {
        Citation ofShop = roleCitation("manager", Optional.of("shop"));
        Citation ofRealm = roleCitation("manager", Optional.empty());
        Citation ofOther = roleCitation("manager", Optional.of("other"));
        Citations citations = new Citations(List.of(ofShop, ofRealm, ofOther), List.of());

        assertThat(citations.of(ElementRef.clientRole("shop", "manager"))).containsExactly(ofShop);
        assertThat(citations.of(ElementRef.realmRole("manager"))).containsExactly(ofRealm);
        assertThat(citations.possibly(ElementRef.clientRole("shop", "manager"))).isEmpty();
        assertThat(citations.possibly(ElementRef.clientRole("{{c}}", "manager")))
                .containsExactly(ofShop, ofOther);
    }

    @Test
    void aMentionNamesTheIdentifierAloneOrBetweenQuotes() {
        Mention quoted = new Mention(CITING, KeyPath.parse("policies"), "[{\"id\":\"shop-web/manager\"}]");
        Mention plain = new Mention(CITING, KeyPath.parse("policies"), "shop-web/manager");
        Mention longer = new Mention(CITING, KeyPath.parse("policies"), "[{\"id\":\"shop-web/manager2\"}]");
        Mention embedded = new Mention(CITING, KeyPath.parse("policies"), "ashop-web/manager");
        Citations citations = new Citations(List.of(), List.of(quoted, plain, longer, embedded));

        assertThat(citations.mentioning(ElementRef.clientRole("shop-web", "manager")))
                .containsExactly(quoted, plain);
        assertThat(citations.mentioning(ElementRef.realmRole("manager"))).isEmpty();
        assertThat(citations.mentioning(ElementRef.realmRole("manager2"))).isEmpty();
    }

    @Test
    void aMentionOfARealmRoleOrAGroupUsesItsId() {
        Mention mention = new Mention(CITING, KeyPath.parse("policies"), "[\"/a/b\"]");
        Citations citations = new Citations(List.of(), List.of(mention));

        assertThat(citations.mentioning(ElementRef.group("/a/b"))).containsExactly(mention);
        assertThat(citations.mentioning(ElementRef.group("/a"))).isEmpty();
    }

    @Test
    void noneIsEmpty() {
        assertThat(Citations.none().citations()).isEmpty();
        assertThat(Citations.none().mentions()).isEmpty();
    }

    @Test
    void aCitationIsRemovableWhenItHasARemoval() {
        Citation removable = new Citation(
                ElementRef.realmRole("a"),
                CITING,
                KeyPath.parse("realmRoles"),
                "a",
                Optional.of(new Removal.Entry(new Origin("g.yaml", 4))));

        assertThat(removable.removable()).isTrue();
        assertThat(roleCitation("a", Optional.empty()).removable()).isFalse();
    }

    @Test
    void writtenKeysKeepTheOrderOfTheFile() {
        Map<KeyPath, WrittenValue> values = new LinkedHashMap<>();
        values.put(KeyPath.parse("z"), new WrittenValue.Text("1"));
        values.put(KeyPath.parse("a"), new WrittenValue.Texts(List.of("x", "y")));
        values.put(KeyPath.parse("m"), new WrittenValue.Items(List.of(Map.of("k", "v"))));

        assertThat(new WrittenKeys(values).values().keySet())
                .extracting(KeyPath::toString)
                .containsExactly("z", "a", "m");
        assertThat(WrittenKeys.empty().values()).isEmpty();
    }
}
