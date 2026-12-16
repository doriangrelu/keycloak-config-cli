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

import static io.github.doriangrelu.keycloak.config.domain.definition.rules.RealmRulesFixtures.keys;
import static io.github.doriangrelu.keycloak.config.domain.definition.rules.RealmRulesFixtures.listed;
import static io.github.doriangrelu.keycloak.config.domain.definition.rules.RealmRulesFixtures.namedRealm;
import static io.github.doriangrelu.keycloak.config.domain.definition.rules.RealmRulesFixtures.scalar;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.doriangrelu.keycloak.config.domain.definition.DefaultRole;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DefaultRolesRuleTest {

    private static final BuiltIns BUILT_INS = new BuiltIns(Set.of(), Set.of(), Map.of());

    private final DefaultRolesRule rule = new DefaultRolesRule();

    private Outcome check(final String realm, final ElementKeys keys) {
        return this.rule.check(keys, new RealmContext(namedRealm(realm), Optional.empty(), BUILT_INS));
    }

    private static ElementKeys role(final String name, final String... composites) {
        return keys("name", scalar(name), "composites.realm", listed(composites));
    }

    @Test
    void identity() {
        assertThat(this.rule.id()).isEqualTo("realm.default-roles.no-offline-access");
        assertThat(this.rule.element()).isEqualTo(RuleElement.ROLE);
        assertThat(this.rule.severity()).isEqualTo(Severity.ADVICE);
        assertThat(this.rule.message()).contains("offline_access").contains("uma_authorization");
    }

    @Test
    void aDefaultRoleWithoutTheTwoRolesPasses() {
        assertThat(check("Shop", role("default-roles-shop"))).isEqualTo(Outcome.PASSED);
    }

    @Test
    void aDefaultRoleWithOfflineAccessFails() {
        assertThat(check("Shop", role("default-roles-shop", "offline_access"))).isEqualTo(Outcome.FAILED);
        assertThat(check("Shop", role("default-roles-shop", "uma_authorization")))
                .isEqualTo(Outcome.FAILED);
    }

    @Test
    void aDefaultRoleWithoutRealmCompositesPasses() {
        assertThat(check("Shop", keys("name", scalar("default-roles-shop")))).isEqualTo(Outcome.PASSED);
    }

    @Test
    void anotherRoleIsNotChecked() {
        assertThat(check("Shop", role("default-roles-Shop", "offline_access"))).isEqualTo(Outcome.PASSED);
        assertThat(check("Shop", role("default-roles-other", "offline_access"))).isEqualTo(Outcome.PASSED);
    }

    @Test
    void aClientRoleIsNotConcerned() {
        ElementKeys clientRole = keys(
                "name",
                scalar("default-roles-shop"),
                "client",
                scalar("web"),
                "composites.realm",
                listed("offline_access"));
        assertThat(this.rule.appliesTo(clientRole)).isFalse();
        assertThat(this.rule.appliesTo(role("default-roles-shop"))).isTrue();
        assertThat(this.rule.appliesTo(role("editor"))).isFalse();
        assertThat(this.rule.appliesTo(ElementKeys.empty())).isFalse();
    }

    @Test
    void aTemplatedRealmOrRoleIsUnverifiable() {
        assertThat(check("{{realm}}", role("default-roles-shop", "offline_access")))
                .isEqualTo(Outcome.UNVERIFIABLE);
        assertThat(check("Shop", role("default-roles-{{x}}", "offline_access"))).isEqualTo(Outcome.UNVERIFIABLE);
        assertThat(check("Shop", role("default-roles-shop", "{{role}}"))).isEqualTo(Outcome.UNVERIFIABLE);
    }

    @Test
    void theHardenedRoleIsNamedInLowerCase() {
        DefaultRole hardened = DefaultRole.hardened("Shop");
        assertThat(hardened.name()).isEqualTo("default-roles-shop");
        assertThat(hardened.realmComposites()).isEmpty();
        assertThat(hardened.clientComposites()).isEqualTo(Map.of("account", List.of("view-profile", "manage-account")));
    }

    @Test
    void theFixRemovesOfflineAccessAndUmaAuthorization() {
        ElementKeys role =
                role("default-roles-shop", "editor", "offline_access", "reader", "uma_authorization", "admin");

        assertThat(this.rule.fixes(role))
                .containsExactly(KeyChange.set(
                        KeyPath.parse("composites.realm"),
                        Optional.of(listed("editor", "offline_access", "reader", "uma_authorization", "admin")),
                        listed("editor", "reader", "admin")));
    }

    @Test
    void aTemplatedCompositeIsKept() {
        assertThat(this.rule.fixes(role("default-roles-shop", "{{role}}", "offline_access")))
                .containsExactly(KeyChange.set(
                        KeyPath.parse("composites.realm"),
                        Optional.of(listed("{{role}}", "offline_access")),
                        listed("{{role}}")));
    }

    @Test
    void aRoleWithoutTheTwoRolesHasNoFix() {
        assertThat(this.rule.fixes(role("default-roles-shop", "editor"))).isEmpty();
        assertThat(this.rule.fixes(keys("name", scalar("default-roles-shop")))).isEmpty();
    }
}
