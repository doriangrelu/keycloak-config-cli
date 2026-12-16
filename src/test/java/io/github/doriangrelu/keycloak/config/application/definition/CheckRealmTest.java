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

import io.github.doriangrelu.keycloak.config.application.definition.port.KeycloakBuiltIns;
import io.github.doriangrelu.keycloak.config.application.definition.port.RuleFiles;
import io.github.doriangrelu.keycloak.config.domain.definition.ApplicationType;
import io.github.doriangrelu.keycloak.config.domain.definition.ClientDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.Defined;
import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.RealmDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.RoleDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import io.github.doriangrelu.keycloak.config.domain.definition.UnreadableFile;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.BuiltIns;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Check;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.DeclarativeRule;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.ElementKeys;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Operator;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.OrganisationRules;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Outcome;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Rule;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.RuleElement;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Severity;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class CheckRealmTest {

    private static final Origin CLIENT_ORIGIN = new Origin("20-clients.yaml", 3);
    private static final Origin ROLE_ORIGIN = new Origin("30-roles.yaml", 2);
    private static final Origin CLIENT_ORIGIN_IN_ENV = new Origin("env/dev/20-clients.yaml", 1);

    private static final DeclarativeRule SSL = new DeclarativeRule(
            "realm.ssl",
            RuleElement.REALM,
            Optional.empty(),
            List.of(),
            ElementKeys.empty(),
            List.of(new Check(KeyPath.parse("sslRequired"), Operator.EQUALS, List.of("external"))),
            Severity.REQUIRED,
            "SSL is required.");

    private static ClientDefinition client(final String clientId) {
        return new ClientDefinition(
                TemplatedValue.of(clientId),
                Optional.empty(),
                Optional.empty(),
                ApplicationType.API,
                List.of(),
                List.of(),
                Map.of(),
                Optional.empty());
    }

    private static RealmDefinition realm(
            final List<Defined<ClientDefinition>> clients, final List<UnreadableFile> bad) {
        RoleDefinition role = new RoleDefinition(TemplatedValue.of("reader"), Optional.empty(), Optional.empty());
        return new RealmDefinition(
                "demo", Optional.empty(), clients, List.of(new Defined<>(role, ROLE_ORIGIN)), List.of(), Set.of(), bad);
    }

    private static RealmDefinition realm() {
        return realm(List.of(new Defined<>(client("app"), CLIENT_ORIGIN)), List.of());
    }

    @Test
    void aRealmWithoutFindingIsClean() {
        FakeRealmDefinitions definitions = new FakeRealmDefinitions(realm());
        definitions.elementKeys.put(CLIENT_ORIGIN, Rules.keys("clientId", "app", "description", "An app"));
        definitions.elementKeys.put(ROLE_ORIGIN, Rules.keys("name", "reader"));
        definitions.realmKeys = Rules.keys("sslRequired", "external");

        RealmExamination examination =
                new CheckRealm(definitions, Rules.of(SSL, Rules.DESCRIBED)).check("demo", warning -> {});

        assertThat(examination.realm()).isEmpty();
        assertThat(examination.elements()).isEmpty();
        assertThat(examination.failures()).isZero();
        assertThat(examination.fixable()).isZero();
    }

    @Test
    void theRealmAndEachElementAreExamined() {
        FakeRealmDefinitions definitions = new FakeRealmDefinitions(realm());
        definitions.elementKeys.put(ROLE_ORIGIN, Rules.keys("name", "reader"));
        definitions.elementKeys.put(CLIENT_ORIGIN, Rules.keys("clientId", "app"));
        definitions.realmKeys = Rules.keys("sslRequired", "none");

        RealmExamination examination =
                new CheckRealm(definitions, Rules.of(SSL, Rules.DESCRIBED)).check("demo", warning -> {});

        assertThat(examination.realm())
                .extracting(fix -> fix.finding().ruleId())
                .containsExactly("realm.ssl");
        assertThat(examination.realm().get(0).fixable()).isTrue();
        assertThat(examination.elements()).hasSize(1);
        ElementExamination app = examination.elements().get(0);
        assertThat(app.origin()).isEqualTo(CLIENT_ORIGIN);
        assertThat(app.element()).isEqualTo(RuleElement.CLIENT);
        assertThat(app.identifier()).isEqualTo("app");
        assertThat(app.fixes()).extracting(fix -> fix.finding().ruleId()).containsExactly("client.described");
        assertThat(app.fixes().get(0).fixable()).isFalse();
    }

    @Test
    void elementsFollowTheOrderOfTheFiles() {
        Origin first = new Origin("a.yaml", 1);
        Origin second = new Origin("b.yaml", 1);
        RealmDefinition realm =
                realm(List.of(new Defined<>(client("zeta"), second), new Defined<>(client("alpha"), first)), List.of());
        FakeRealmDefinitions definitions = new FakeRealmDefinitions(realm);
        definitions.elementKeys.put(first, Rules.keys("clientId", "alpha"));
        definitions.elementKeys.put(second, Rules.keys("clientId", "zeta"));

        RealmExamination examination =
                new CheckRealm(definitions, Rules.of(Rules.DESCRIBED)).check("demo", warning -> {});

        assertThat(examination.elements())
                .extracting(ElementExamination::identifier)
                .containsExactly("alpha", "zeta");
    }

    @Test
    void anElementInTwoFilesIsExaminedInEach() {
        RealmDefinition realm = realm(
                List.of(
                        new Defined<>(client("app"), CLIENT_ORIGIN),
                        new Defined<>(client("app"), CLIENT_ORIGIN_IN_ENV)),
                List.of());
        FakeRealmDefinitions definitions = new FakeRealmDefinitions(realm);
        definitions.elementKeys.put(CLIENT_ORIGIN, Rules.keys("clientId", "app"));
        definitions.elementKeys.put(CLIENT_ORIGIN_IN_ENV, Rules.keys("clientId", "app"));

        RealmExamination examination =
                new CheckRealm(definitions, Rules.of(Rules.DESCRIBED)).check("demo", warning -> {});

        assertThat(examination.elements())
                .extracting(ElementExamination::origin)
                .containsExactly(CLIENT_ORIGIN, CLIENT_ORIGIN_IN_ENV);
    }

    @Test
    void aReadOnlyRealmIsStillChecked() {
        RealmDefinition realm = realm(
                List.of(new Defined<>(client("app"), CLIENT_ORIGIN)),
                List.of(new UnreadableFile("40-broken.yaml", 1, "Unreadable")));
        assertThat(realm.isReadOnly()).isTrue();
        FakeRealmDefinitions definitions = new FakeRealmDefinitions(realm);
        definitions.elementKeys.put(CLIENT_ORIGIN, Rules.keys("clientId", "app"));

        RealmExamination examination =
                new CheckRealm(definitions, Rules.of(Rules.DESCRIBED)).check("demo", warning -> {});

        assertThat(examination.elements()).hasSize(1);
        assertThat(examination.failures()).isEqualTo(1);
    }

    @Test
    void theWarningsOfTheBuiltInsArePassedOn() {
        RuleFiles files = new RuleFiles() {
            @Override
            public List<Rule> base() {
                return List.of();
            }

            @Override
            public OrganisationRules organisation() {
                return OrganisationRules.none();
            }
        };
        KeycloakBuiltIns builtIns = new KeycloakBuiltIns() {
            @Override
            public BuiltIns builtIns() {
                return BuiltIns.none();
            }

            @Override
            public BuiltIns builtIns(final Consumer<String> warnings) {
                warnings.accept("Reference realm used.");
                return BuiltIns.none();
            }
        };
        RuleBook book = new RuleBook(files, List.of(), builtIns);
        List<String> warnings = new ArrayList<>();

        new CheckRealm(new FakeRealmDefinitions(realm()), book).check("demo", warnings::add);

        assertThat(warnings).containsExactly("Reference realm used.");
    }

    @Test
    void failuresAndFixableAreCounted() {
        FakeRealmDefinitions definitions = new FakeRealmDefinitions(realm());
        definitions.elementKeys.put(
                CLIENT_ORIGIN, Rules.withList(Rules.keys("clientId", "app"), "redirectUris", "{{uri}}"));
        definitions.realmKeys = Rules.keys("sslRequired", "none");
        RuleBook book = Rules.of(SSL, Rules.DESCRIBED, Rules.NO_WILDCARD);

        RealmExamination examination = new CheckRealm(definitions, book).check("demo", warning -> {});

        assertThat(examination.elements().get(0).fixes())
                .extracting(fix -> fix.finding().outcome())
                .containsExactly(Outcome.FAILED, Outcome.UNVERIFIABLE);
        assertThat(examination.failures()).isEqualTo(2);
        assertThat(examination.fixable()).isEqualTo(1);
    }

    @Test
    void anUnknownFolderIsReported() {
        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> new CheckRealm(new FakeRealmDefinitions(realm()), Rules.none()).check("nope", w -> {}))
                .isInstanceOf(UnknownRealmFolderException.class);
    }
}
