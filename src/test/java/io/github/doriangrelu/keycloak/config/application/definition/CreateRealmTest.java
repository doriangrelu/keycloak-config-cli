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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.doriangrelu.keycloak.config.domain.definition.DefaultRole;
import io.github.doriangrelu.keycloak.config.domain.definition.DefinitionFormat;
import io.github.doriangrelu.keycloak.config.domain.definition.RealmDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Check;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.DeclarativeRule;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.DefaultRolesRule;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Disablement;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.ElementKeys;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Operator;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.OrganisationRules;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.RuleElement;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Severity;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CreateRealmTest {

    private static final RealmDefinition DEMO =
            new RealmDefinition("demo", Optional.empty(), List.of(), List.of(), List.of(), Set.of(), List.of());
    private static final TemplatedValue REALM = TemplatedValue.of("{{env}}-mon-realm");

    private final FakeRealmDefinitions definitions = new FakeRealmDefinitions(DEMO);
    private final CreateRealm createRealm = new CreateRealm(this.definitions, Rules.none());

    @Test
    void aNewFolderIsCreatedThroughThePort() {
        CreatedRealm file = this.createRealm.create("mon-realm", REALM, DefinitionFormat.YAML);

        assertThat(file.realmFile()).isEqualTo("00-realm.yaml");
        assertThat(file.rolesFile()).isEmpty();
        assertThat(this.definitions.created).containsExactly("mon-realm");
    }

    @ParameterizedTest
    @ValueSource(strings = {"../x", ".x", "a/b", "a\\b", "", "..", "-x", "demo."})
    void anInvalidFolderNameIsRefusedBeforeAnyWrite(final String folder) {
        assertThatThrownBy(() -> this.createRealm.create(folder, REALM, DefinitionFormat.YAML))
                .isInstanceOf(InvalidRealmFolderException.class);

        assertThat(this.definitions.created).isEmpty();
    }

    @Test
    void anExistingFolderIsRefusedBeforeAnyWrite() {
        assertThatThrownBy(() -> this.createRealm.create("demo", REALM, DefinitionFormat.JSON))
                .isInstanceOf(RealmFolderExistsException.class)
                .hasMessage("Realm folder 'demo' already exists: use 'realm open demo'");

        assertThat(this.definitions.created).isEmpty();
    }

    @Test
    void aFolderThatDiffersByCaseOnlyIsRefusedBeforeAnyWrite() {
        assertThatThrownBy(() -> this.createRealm.create("Demo", REALM, DefinitionFormat.JSON))
                .isInstanceOf(RealmFolderExistsException.class);

        assertThat(this.definitions.created).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"my realm", "{{x", "demo.", "../x"})
    void checkFolderRefusesAnInvalidName(final String folder) {
        assertThatThrownBy(() -> this.createRealm.checkFolder(folder)).isInstanceOf(InvalidRealmFolderException.class);
    }

    @Test
    void checkFolderRefusesAnExistingFolderIgnoringTheCase() {
        assertThatThrownBy(() -> this.createRealm.checkFolder("DEMO")).isInstanceOf(RealmFolderExistsException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"bin", "BIN", "empty"})
    void checkFolderRefusesAnExistingFolderThatIsNoRealmFolder(final String folder) {
        this.definitions.otherEntries("bin", "empty");

        assertThatThrownBy(() -> this.createRealm.checkFolder(folder)).isInstanceOf(RealmFolderExistsException.class);
        assertThat(this.definitions.created).isEmpty();
    }

    @Test
    void checkFolderRefusesTheFolderOfASingleRealmRootFirst() {
        FakeRealmDefinitions single = new FakeRealmDefinitions(DEMO).singleRealmFolder("realms");
        CreateRealm onSingle = new CreateRealm(single, Rules.none());

        assertThatThrownBy(() -> onSingle.checkFolder("shop")).isInstanceOf(SingleRealmFolderException.class);
        assertThatThrownBy(() -> onSingle.checkFolder("realms")).isInstanceOf(SingleRealmFolderException.class);
        assertThatThrownBy(() -> onSingle.checkRoot()).isInstanceOf(SingleRealmFolderException.class);
    }

    @Test
    void aMixedRootIsRefusedByCheckFolderAndCreate() {
        FakeRealmDefinitions mixed = new FakeRealmDefinitions(DEMO).mixedWith("a", "b");
        CreateRealm onMixed = new CreateRealm(mixed, Rules.none());

        assertThatThrownBy(() -> onMixed.checkFolder("shop")).isInstanceOf(MixedRealmLayoutException.class);
        assertThatThrownBy(() -> onMixed.create("shop", REALM, DefinitionFormat.YAML))
                .isInstanceOf(MixedRealmLayoutException.class);
        assertThat(mixed.created).isEmpty();
    }

    @Test
    void checkRootAcceptsARootOfRealmFolders() {
        this.createRealm.checkRoot();
    }

    @Test
    void checkFolderAcceptsAFreeFolderAndWritesNothing() {
        this.createRealm.checkFolder("mon-realm");

        assertThat(this.definitions.created).isEmpty();
    }

    private static DeclarativeRule realmRule(final boolean withDefault) {
        return new DeclarativeRule(
                "realm.ssl",
                RuleElement.REALM,
                Optional.empty(),
                List.of(),
                withDefault ? Rules.keys("sslRequired", "external") : ElementKeys.empty(),
                List.of(new Check(KeyPath.parse("sslRequired"), Operator.EQUALS, List.of("external"))),
                Severity.REQUIRED,
                "SSL is required.");
    }

    @Test
    void realmDefaultsAreWritten() {
        CreateRealm withRules = new CreateRealm(this.definitions, Rules.of(realmRule(true)));

        withRules.create("mon-realm", REALM, DefinitionFormat.YAML);

        assertThat(this.definitions.createdKeys).containsExactly(Rules.keys("sslRequired", "external"));
    }

    @Test
    void aRequiredFailureOfTheNewRealmRefusesBeforeAnyWrite() {
        CreateRealm withRules = new CreateRealm(this.definitions, Rules.of(realmRule(false)));

        assertThatThrownBy(() -> withRules.create("mon-realm", REALM, DefinitionFormat.YAML))
                .isInstanceOf(RuleViolationException.class)
                .hasMessageContaining("- realm.ssl: SSL is required.");
        assertThat(this.definitions.created).isEmpty();
    }

    private static DeclarativeRule hardeningRule(final ElementKeys defaults, final Check check) {
        return new DeclarativeRule(
                "realm.hardening",
                RuleElement.REALM,
                Optional.empty(),
                List.of(),
                defaults,
                List.of(check),
                Severity.REQUIRED,
                "Lock the account.");
    }

    @Test
    void realmCreateChecksTheRealmWithItsDefaults() {
        ElementKeys defaults = Rules.keys("failureFactor", "5");
        CreateRealm satisfied = new CreateRealm(
                this.definitions,
                Rules.of(hardeningRule(
                        defaults, new Check(KeyPath.parse("failureFactor"), Operator.AT_MOST, List.of("10")))));

        satisfied.create("mon-realm", REALM, DefinitionFormat.YAML);

        assertThat(this.definitions.created).containsExactly("mon-realm");
        assertThat(this.definitions.createdKeys).containsExactly(defaults);
    }

    @Test
    void realmCreateIsBlockedWhenTheDefaultsDoNotSatisfyARequiredRule() {
        CreateRealm blocked = new CreateRealm(
                this.definitions,
                Rules.of(hardeningRule(
                        Rules.keys("failureFactor", "50"),
                        new Check(KeyPath.parse("failureFactor"), Operator.AT_MOST, List.of("10")))));

        assertThatThrownBy(() -> blocked.create("mon-realm", REALM, DefinitionFormat.YAML))
                .isInstanceOf(RuleViolationException.class)
                .hasMessageContaining("- realm.hardening: Lock the account.");
        assertThat(this.definitions.created).isEmpty();
    }

    private static final TemplatedValue SHOP = TemplatedValue.of("Shop");

    @Test
    void theDefaultRoleIsPassedWhenTheRuleIsActive() {
        new CreateRealm(this.definitions, Rules.of(new DefaultRolesRule())).create("shop", SHOP, DefinitionFormat.YAML);

        assertThat(this.definitions.createdDefaultRoles).containsExactly(Optional.of(DefaultRole.hardened("Shop")));
    }

    @Test
    void noDefaultRoleWhenTheRuleIsDisabled() {
        new CreateRealm(this.definitions, Rules.disabling(DefaultRolesRule.ID, new DefaultRolesRule()))
                .create("shop", SHOP, DefinitionFormat.YAML);

        assertThat(this.definitions.createdDefaultRoles).containsExactly(Optional.empty());
    }

    @Test
    void noDefaultRoleWhenTheRuleIsDisabledForThatRole() {
        OrganisationRules organisation = new OrganisationRules(
                List.of(), List.of(new Disablement(DefaultRolesRule.ID, Set.of("default-roles-shop"), "Managed.")));
        CreatedRealm created = new CreateRealm(this.definitions, Rules.of(organisation, new DefaultRolesRule()))
                .create("shop", SHOP, DefinitionFormat.YAML);

        assertThat(this.definitions.createdDefaultRoles).containsExactly(Optional.empty());
        assertThat(created.rolesFile()).isEmpty();
    }

    @Test
    void theDefaultRoleIsWrittenWhenTheRuleIsDisabledForAnotherRole() {
        OrganisationRules organisation = new OrganisationRules(
                List.of(), List.of(new Disablement(DefaultRolesRule.ID, Set.of("default-roles-other"), "Managed.")));
        CreatedRealm created = new CreateRealm(this.definitions, Rules.of(organisation, new DefaultRolesRule()))
                .create("shop", SHOP, DefinitionFormat.JSON);

        assertThat(this.definitions.createdDefaultRoles).containsExactly(Optional.of(DefaultRole.hardened("Shop")));
        assertThat(created.rolesFile()).contains("30-roles.json");
    }

    @Test
    void noDefaultRoleForATemplatedRealm() {
        new CreateRealm(this.definitions, Rules.of(new DefaultRolesRule()))
                .create("shop", TemplatedValue.of("{{env}}-shop"), DefinitionFormat.YAML);

        assertThat(this.definitions.createdDefaultRoles).containsExactly(Optional.empty());
    }
}
