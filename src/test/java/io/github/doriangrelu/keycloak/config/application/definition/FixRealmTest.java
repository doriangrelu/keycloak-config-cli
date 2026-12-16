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

import io.github.doriangrelu.keycloak.config.domain.definition.ApplicationType;
import io.github.doriangrelu.keycloak.config.domain.definition.ClientDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.Defined;
import io.github.doriangrelu.keycloak.config.domain.definition.KeyTarget;
import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.RealmDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import io.github.doriangrelu.keycloak.config.domain.definition.UnreadableFile;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Check;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.DeclarativeRule;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.ElementKeys;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyChange;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyValue;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Operator;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Outcome;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.RealmContext;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Rule;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.RuleElement;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Severity;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class FixRealmTest {

    private static final String REALM_FILE = "00-realm.yaml";
    private static final String REALM_FILE_QUA = "00-realm.qua.yaml";
    private static final String SECURITY_FILE = "10-security.yaml";
    private static final Origin CLIENT_ORIGIN = new Origin("20-clients.yaml", 3);
    private static final Origin CLIENT_ORIGIN_QUA = new Origin("20-clients.qua.yaml", 3);

    private static final DeclarativeRule SSL = realmRule("realm.ssl", Severity.REQUIRED, "sslRequired", "external");

    private static final DeclarativeRule EMAIL_LOGIN =
            realmRule("realm.email-login", Severity.ADVICE, "loginWithEmailAllowed", "true");

    private static final DeclarativeRule EVENTS = new DeclarativeRule(
            "realm.events",
            RuleElement.REALM,
            Optional.empty(),
            List.of(),
            ElementKeys.empty(),
            List.of(
                    new Check(KeyPath.parse("eventsEnabled"), Operator.EQUALS, List.of("true")),
                    new Check(KeyPath.parse("adminEventsEnabled"), Operator.EQUALS, List.of("true"))),
            Severity.REQUIRED,
            "Record the events.");

    private static final DeclarativeRule NO_IMPLICIT = new DeclarativeRule(
            "client.no-implicit",
            RuleElement.CLIENT,
            Optional.empty(),
            List.of(),
            ElementKeys.empty(),
            List.of(new Check(KeyPath.parse("implicitFlowEnabled"), Operator.EQUALS, List.of("false"))),
            Severity.REQUIRED,
            "The implicit flow is deprecated.");

    private static DeclarativeRule realmRule(
            final String id, final Severity severity, final String key, final String value) {
        return new DeclarativeRule(
                id,
                RuleElement.REALM,
                Optional.empty(),
                List.of(),
                ElementKeys.empty(),
                List.of(new Check(KeyPath.parse(key), Operator.EQUALS, List.of(value))),
                severity,
                "Rule " + id + ".");
    }

    private static ClientDefinition client(final String clientId) {
        return new ClientDefinition(
                TemplatedValue.of(clientId),
                Optional.empty(),
                Optional.empty(),
                ApplicationType.CUSTOM,
                List.of(),
                List.of(),
                Map.of(),
                Optional.empty());
    }

    private static RealmDefinition realm(final List<Origin> clients, final List<UnreadableFile> bad) {
        return new RealmDefinition(
                "demo",
                Optional.empty(),
                clients.stream()
                        .map(origin -> new Defined<>(client("app"), origin))
                        .toList(),
                List.of(),
                List.of(),
                Set.of(),
                bad);
    }

    private static RealmDefinition realm(final Origin... clients) {
        return realm(List.of(clients), List.of());
    }

    private static Optional<KeyValue> value(final String text) {
        return Optional.of(new KeyValue.Scalar(TemplatedValue.of(text)));
    }

    private static KeyChange set(final String key, final Optional<KeyValue> before, final String after) {
        return new KeyChange(KeyPath.parse(key), before, value(after));
    }

    /** The realm files: {@code 00-realm.yaml} with the realm key, the realm file. */
    private static FakeRealmDefinitions definitions(final RealmDefinition realm) {
        FakeRealmDefinitions definitions = new FakeRealmDefinitions(realm);
        definitions.realmKeysByFile.put(REALM_FILE, Rules.keys("realm", "demo"));
        definitions.realmFile = Optional.of(REALM_FILE);
        return definitions;
    }

    /** {@code sslRequired: none} written in {@code 10-security.yaml}. */
    private static FakeRealmDefinitions sslNone() {
        FakeRealmDefinitions definitions = definitions(realm());
        definitions.realmKeysByFile.put(SECURITY_FILE, Rules.keys("realm", "demo", "sslRequired", "none"));
        definitions.realmKeys = Rules.keys("realm", "demo", "sslRequired", "none");
        return definitions;
    }

    /** A public client with the standard and the implicit flows: custom, a SPA without the implicit flow. */
    private static ElementKeys implicitClient(final String implicit) {
        return Rules.keys(
                "clientId",
                "app",
                "publicClient",
                "true",
                "standardFlowEnabled",
                "true",
                "implicitFlowEnabled",
                implicit,
                "directAccessGrantsEnabled",
                "false",
                "serviceAccountsEnabled",
                "false");
    }

    private static FixRealm fixRealm(final FakeRealmDefinitions definitions, final RuleBook rules) {
        return new FixRealm(definitions, new CheckRealm(definitions, rules), rules);
    }

    @Test
    void aRealmFixGoesToTheFileThatHoldsTheKey() {
        FakeRealmDefinitions definitions = sslNone();

        FixPlan plan = fixRealm(definitions, Rules.of(SSL)).plan("demo", FixFilter.all());

        assertThat(plan.fixes()).hasSize(1);
        PlannedFix fix = plan.fixes().get(0);
        assertThat(fix.identifier()).isEqualTo("realm");
        assertThat(fix.ruleId()).isEqualTo("realm.ssl");
        assertThat(fix.severity()).isEqualTo(Severity.REQUIRED);
        assertThat(fix.changes()).containsExactly(set("sslRequired", value("none"), "external"));
        assertThat(fix.writes())
                .containsExactly(Map.entry(
                        new KeyTarget.Realm(SECURITY_FILE), List.of(set("sslRequired", value("none"), "external"))));
        assertThat(fix.files()).containsExactly(SECURITY_FILE);
        assertThat(fix.typeChange()).isEmpty();
        assertThat(plan.byHand()).isEmpty();
    }

    @Test
    void aMissingRealmKeyGoesToTheRealmFile() {
        FakeRealmDefinitions definitions = definitions(realm());
        definitions.realmKeysByFile.put(REALM_FILE, Rules.keys("realm", "demo", "eventsEnabled", "false"));
        definitions.realmKeysByFile.put("05-more.yaml", Rules.keys("realm", "demo"));
        definitions.realmKeys = Rules.keys("realm", "demo", "eventsEnabled", "false");

        FixPlan plan = fixRealm(definitions, Rules.of(EVENTS)).plan("demo", FixFilter.all());

        assertThat(plan.fixes()).hasSize(1);
        assertThat(plan.fixes().get(0).writes())
                .containsExactly(Map.entry(
                        new KeyTarget.Realm(REALM_FILE),
                        List.of(
                                set("eventsEnabled", value("false"), "true"),
                                set("adminEventsEnabled", Optional.empty(), "true"))));
    }

    @Test
    void aRealmKeyInTwoFilesIsWrittenInBoth() {
        FakeRealmDefinitions definitions = definitions(realm());
        definitions.realmKeysByFile.put(REALM_FILE, Rules.keys("realm", "demo", "sslRequired", "none"));
        definitions.realmKeysByFile.put(REALM_FILE_QUA, Rules.keys("sslRequired", "none"));
        definitions.realmKeys = Rules.keys("realm", "demo", "sslRequired", "none");

        PlannedFix fix = fixRealm(definitions, Rules.of(SSL))
                .plan("demo", FixFilter.all())
                .fixes()
                .get(0);

        assertThat(fix.writes()).containsOnlyKeys(new KeyTarget.Realm(REALM_FILE), new KeyTarget.Realm(REALM_FILE_QUA));
        assertThat(fix.files()).containsExactly(REALM_FILE_QUA, REALM_FILE);
    }

    @Test
    void aRealmKeyOnlyInAnEnvironmentFileIsAlsoWrittenToTheRealmFile() {
        FakeRealmDefinitions definitions = definitions(realm());
        definitions.realmKeysByFile.put(REALM_FILE_QUA, Rules.keys("sslRequired", "none"));
        definitions.realmKeys = Rules.keys("realm", "demo", "sslRequired", "none");

        PlannedFix fix = fixRealm(definitions, Rules.of(SSL))
                .plan("demo", FixFilter.all())
                .fixes()
                .get(0);

        assertThat(fix.writes()).containsOnlyKeys(new KeyTarget.Realm(REALM_FILE_QUA), new KeyTarget.Realm(REALM_FILE));
        assertThat(fix.files()).containsExactly(REALM_FILE_QUA, REALM_FILE);
    }

    @Test
    void aNestedRealmKeyGoesToTheFileOfItsTopLevelObject() {
        FakeRealmDefinitions definitions = definitions(realm());
        definitions.realmKeysByFile.put(
                SECURITY_FILE, Rules.keys("browserSecurityHeaders.contentSecurityPolicy", "frame-src 'self'"));
        definitions.realmKeys =
                Rules.keys("realm", "demo", "browserSecurityHeaders.contentSecurityPolicy", "frame-src 'self'");

        PlannedFix fix = fixRealm(
                        definitions,
                        Rules.of(realmRule(
                                "realm.frames",
                                Severity.REQUIRED,
                                "browserSecurityHeaders.xFrameOptions",
                                "SAMEORIGIN")))
                .plan("demo", FixFilter.all())
                .fixes()
                .get(0);

        assertThat(fix.writes())
                .containsExactly(Map.entry(
                        new KeyTarget.Realm(SECURITY_FILE),
                        List.of(set("browserSecurityHeaders.xFrameOptions", Optional.empty(), "SAMEORIGIN"))));
    }

    @Test
    void aPlaceholderInAnotherFileMakesTheRealmFixByHand() {
        FakeRealmDefinitions definitions = definitions(realm());
        definitions.realmKeysByFile.put(REALM_FILE_QUA, Rules.keys("sslRequired", "none"));
        definitions.realmKeysByFile.put(REALM_FILE, Rules.keys("realm", "demo", "sslRequired", "{{ssl}}"));
        definitions.realmKeys = Rules.keys("realm", "demo", "sslRequired", "none");

        FixPlan plan = fixRealm(definitions, Rules.of(SSL)).plan("demo", FixFilter.all());

        assertThat(plan.fixes()).isEmpty();
        assertThat(plan.byHand())
                .extracting(byHand -> byHand.finding().ruleId())
                .containsExactly("realm.ssl");
    }

    @Test
    void aDifferentValueInAnotherFileMakesTheRealmFixByHand() {
        FakeRealmDefinitions definitions = definitions(realm());
        definitions.realmKeysByFile.put(REALM_FILE_QUA, Rules.keys("sslRequired", "none"));
        definitions.realmKeysByFile.put(REALM_FILE, Rules.keys("realm", "demo", "sslRequired", "all"));
        definitions.realmKeys = Rules.keys("realm", "demo", "sslRequired", "none");

        FixPlan plan = fixRealm(definitions, Rules.of(SSL)).plan("demo", FixFilter.all());

        assertThat(plan.fixes()).isEmpty();
        assertThat(plan.byHand()).extracting(ByHand::identifier).containsExactly("realm");
    }

    @Test
    void identicalFixesOfTwoCopiesAreMerged() {
        FakeRealmDefinitions definitions = definitions(realm(CLIENT_ORIGIN, CLIENT_ORIGIN_QUA));
        definitions.elementKeys.put(CLIENT_ORIGIN, implicitClient("true"));
        definitions.elementKeys.put(CLIENT_ORIGIN_QUA, implicitClient("true"));

        FixPlan plan = fixRealm(definitions, Rules.of(NO_IMPLICIT)).plan("demo", FixFilter.all());

        assertThat(plan.fixes()).hasSize(1);
        PlannedFix fix = plan.fixes().get(0);
        assertThat(fix.identifier()).isEqualTo("app");
        assertThat(fix.writes())
                .containsOnlyKeys(new KeyTarget.Element(CLIENT_ORIGIN), new KeyTarget.Element(CLIENT_ORIGIN_QUA));
        assertThat(fix.files()).containsExactly("20-clients.qua.yaml", "20-clients.yaml");
    }

    @Test
    void differentFixesOfTwoCopiesStaySeparate() {
        FakeRealmDefinitions definitions = definitions(realm(CLIENT_ORIGIN, CLIENT_ORIGIN_QUA));
        definitions.elementKeys.put(CLIENT_ORIGIN, implicitClient("true"));
        definitions.elementKeys.put(CLIENT_ORIGIN_QUA, implicitClient("yes"));

        FixPlan plan = fixRealm(definitions, Rules.of(NO_IMPLICIT)).plan("demo", FixFilter.all());

        assertThat(plan.fixes()).hasSize(2);
        assertThat(plan.fixes().get(0).writes()).containsOnlyKeys(new KeyTarget.Element(CLIENT_ORIGIN));
        assertThat(plan.fixes().get(1).writes()).containsOnlyKeys(new KeyTarget.Element(CLIENT_ORIGIN_QUA));
    }

    @Test
    void aClientBecomingASpaAnnouncesItsTypeWithoutItsDefaults() {
        FakeRealmDefinitions definitions = definitions(realm(CLIENT_ORIGIN));
        definitions.elementKeys.put(CLIENT_ORIGIN, implicitClient("true"));
        FixRealm fixRealm = fixRealm(definitions, Rules.of(NO_IMPLICIT, Rules.SPA_PKCE));

        FixPlan plan = fixRealm.plan("demo", FixFilter.all());

        assertThat(plan.fixes()).hasSize(1);
        PlannedFix fix = plan.fixes().get(0);
        assertThat(fix.typeChange()).contains(new TypeChange(ApplicationType.CUSTOM, ApplicationType.SPA));
        assertThat(fix.changes()).containsExactly(set("implicitFlowEnabled", value("true"), "false"));

        fixRealm.apply("demo", plan.fixes());

        assertThat(definitions.changed)
                .containsExactly(Map.of(
                        new KeyTarget.Element(CLIENT_ORIGIN),
                        List.of(set("implicitFlowEnabled", value("true"), "false"))));
    }

    @Test
    void findingsWithoutFixAreByHand() {
        FakeRealmDefinitions definitions = definitions(realm(CLIENT_ORIGIN));
        definitions.elementKeys.put(
                CLIENT_ORIGIN, Rules.withList(Rules.keys("clientId", "app"), "redirectUris", "{{uri}}"));

        FixPlan plan = fixRealm(definitions, Rules.of(Rules.DESCRIBED, Rules.NO_WILDCARD))
                .plan("demo", FixFilter.all());

        assertThat(plan.fixes()).isEmpty();
        assertThat(plan.byHand()).hasSize(1);
        ByHand byHand = plan.byHand().get(0);
        assertThat(byHand.identifier()).isEqualTo("app");
        assertThat(byHand.finding().ruleId()).isEqualTo("client.described");
        assertThat(byHand.finding().outcome()).isEqualTo(Outcome.FAILED);
    }

    private static FakeRealmDefinitions mixed() {
        FakeRealmDefinitions definitions = definitions(realm(CLIENT_ORIGIN));
        definitions.realmKeysByFile.put(REALM_FILE, Rules.keys("realm", "demo", "sslRequired", "none"));
        definitions.realmKeys = Rules.keys("realm", "demo", "sslRequired", "none");
        definitions.elementKeys.put(CLIENT_ORIGIN, implicitClient("true"));
        return definitions;
    }

    private static RuleBook mixedRules() {
        return Rules.of(SSL, EMAIL_LOGIN, NO_IMPLICIT, Rules.DESCRIBED);
    }

    @Test
    void theSeverityFilterKeepsOneSeverity() {
        FixRealm fixRealm = fixRealm(mixed(), mixedRules());

        FixPlan advice = fixRealm.plan("demo", new FixFilter(Optional.of(Severity.ADVICE), Set.of()));
        FixPlan required = fixRealm.plan("demo", new FixFilter(Optional.of(Severity.REQUIRED), Set.of()));

        assertThat(advice.fixes()).extracting(PlannedFix::ruleId).containsExactly("realm.email-login");
        assertThat(advice.byHand())
                .extracting(byHand -> byHand.finding().ruleId())
                .containsExactly("client.described");
        assertThat(required.fixes()).extracting(PlannedFix::ruleId).containsExactly("realm.ssl", "client.no-implicit");
        assertThat(required.byHand()).isEmpty();
    }

    @Test
    void theRuleFilterKeepsTheGivenRules() {
        FixPlan plan = fixRealm(mixed(), mixedRules())
                .plan("demo", new FixFilter(Optional.empty(), Set.of("realm.ssl", "client.described")));

        assertThat(plan.fixes()).extracting(PlannedFix::ruleId).containsExactly("realm.ssl");
        assertThat(plan.byHand())
                .extracting(byHand -> byHand.finding().ruleId())
                .containsExactly("client.described");
    }

    @Test
    void theSeverityIsReadExactly() {
        assertThat(FixFilter.severityOf("required")).isEqualTo(Severity.REQUIRED);
        assertThat(FixFilter.severityOf("advice")).isEqualTo(Severity.ADVICE);
        assertThatThrownBy(() -> FixFilter.severityOf("Required"))
                .isInstanceOf(UnknownSeverityException.class)
                .hasMessage("Severity 'Required' is not known: required or advice");
    }

    @Test
    void anUnknownRuleIsRefused() {
        FixRealm fixRealm = fixRealm(mixed(), mixedRules());

        assertThatThrownBy(() -> fixRealm.plan("demo", new FixFilter(Optional.empty(), Set.of("realm.nope"))))
                .isInstanceOf(UnknownRuleException.class)
                .hasMessage("Rule 'realm.nope' does not exist: 'rules list' shows the rules in force");
    }

    @Test
    void aDisabledRuleIsKnownButGivesNothing() {
        FixPlan plan = fixRealm(sslNone(), Rules.disabling("realm.ssl", SSL))
                .plan("demo", new FixFilter(Optional.empty(), Set.of("realm.ssl")));

        assertThat(plan.fixes()).isEmpty();
        assertThat(plan.byHand()).isEmpty();
    }

    @Test
    void aReadOnlyRealmIsRefused() {
        FakeRealmDefinitions definitions =
                definitions(realm(List.of(), List.of(new UnreadableFile("40-broken.yaml", 1, "Unreadable"))));
        definitions.realmKeys = Rules.keys("sslRequired", "none");
        FixRealm fixRealm = fixRealm(definitions, Rules.of(SSL));

        assertThatThrownBy(() -> fixRealm.plan("demo", FixFilter.all())).isInstanceOf(ReadOnlyRealmException.class);
        assertThatThrownBy(() -> fixRealm.apply(
                        "demo",
                        List.of(new PlannedFix(
                                "realm",
                                "realm.ssl",
                                Severity.REQUIRED,
                                List.of(set("sslRequired", value("none"), "external")),
                                Map.of(
                                        new KeyTarget.Realm(REALM_FILE),
                                        List.of(set("sslRequired", value("none"), "external"))),
                                Optional.empty()))))
                .isInstanceOf(ReadOnlyRealmException.class);
        assertThat(definitions.changed).isEmpty();
    }

    @Test
    void anUnformattedTargetFileIsRefusedBeforeAnything() {
        FakeRealmDefinitions definitions = sslNone();
        FixRealm fixRealm = fixRealm(definitions, Rules.of(SSL));
        FixPlan plan = fixRealm.plan("demo", FixFilter.all());
        definitions.unformatted.add(SECURITY_FILE);

        assertThatThrownBy(() -> fixRealm.plan("demo", FixFilter.all()))
                .isInstanceOf(UnformattedFileException.class)
                .hasMessage("Run 'realm format' first: " + SECURITY_FILE);
        assertThatThrownBy(() -> fixRealm.apply("demo", plan.fixes())).isInstanceOf(UnformattedFileException.class);
        assertThat(definitions.changed).isEmpty();
    }

    @Test
    void anUnformattedFileNotWrittenIsNoReason() {
        FakeRealmDefinitions definitions = sslNone();
        definitions.unformatted.add("40-groups.yaml");

        FixPlan plan = fixRealm(definitions, Rules.of(SSL)).plan("demo", FixFilter.all());

        assertThat(plan.fixes()).hasSize(1);
    }

    @Test
    void applyWritesOnlyTheChosenFixes() {
        FakeRealmDefinitions definitions = mixed();
        FixRealm fixRealm = fixRealm(definitions, mixedRules());
        FixPlan plan = fixRealm.plan("demo", FixFilter.all());
        PlannedFix implicit = plan.fixes().stream()
                .filter(fix -> fix.ruleId().equals("client.no-implicit"))
                .findFirst()
                .orElseThrow();

        FixResult result = fixRealm.apply("demo", List.of(implicit));

        assertThat(definitions.changed)
                .containsExactly(Map.of(
                        new KeyTarget.Element(CLIENT_ORIGIN),
                        List.of(set("implicitFlowEnabled", value("true"), "false"))));
        assertThat(result.files()).containsExactly("20-clients.yaml");
        assertThat(result.written()).isEqualTo(1);
    }

    @Test
    void applyCountsWhatRemains() {
        FakeRealmDefinitions definitions = mixed();
        FixRealm fixRealm = fixRealm(definitions, mixedRules());
        FixPlan plan = fixRealm.plan("demo", new FixFilter(Optional.of(Severity.REQUIRED), Set.of()));
        definitions.onChangeKeys = () -> {
            definitions.realmKeys = Rules.keys("realm", "demo", "sslRequired", "external");
            definitions.elementKeys.put(CLIENT_ORIGIN, implicitClient("false"));
        };

        FixResult result = fixRealm.apply("demo", plan.fixes());

        assertThat(definitions.changed).hasSize(1);
        assertThat(definitions.changed.get(0))
                .containsOnlyKeys(new KeyTarget.Realm(REALM_FILE), new KeyTarget.Element(CLIENT_ORIGIN));
        assertThat(result.written()).isEqualTo(2);
        assertThat(result.files()).containsExactly(REALM_FILE, "20-clients.yaml");
        // left: realm.email-login and client.described, whatever the filter of the plan
        assertThat(result.remaining()).isEqualTo(2);
    }

    @Test
    void nothingChosenWritesNothing() {
        FakeRealmDefinitions definitions = mixed();

        FixResult result = fixRealm(definitions, mixedRules()).apply("demo", List.of());

        assertThat(definitions.changed).isEmpty();
        assertThat(result.files()).isEmpty();
        assertThat(result.written()).isZero();
    }

    @Test
    void filesChangedSinceThePlanRefuseItsWriting() {
        FakeRealmDefinitions definitions = sslNone();
        FixRealm fixRealm = fixRealm(definitions, Rules.of(SSL));
        FixPlan plan = fixRealm.plan("demo", FixFilter.all());
        definitions.realmKeysByFile.put(SECURITY_FILE, Rules.keys("realm", "demo", "sslRequired", "all"));
        definitions.realmKeys = Rules.keys("realm", "demo", "sslRequired", "all");

        assertThatThrownBy(() -> fixRealm.apply("demo", plan.fixes())).isInstanceOf(RealmFilesChangedException.class);
        assertThat(definitions.changed).isEmpty();
    }

    @Test
    void aChangeThatChangesNothingIsDropped() {
        Rule rule = new Rule() {
            @Override
            public String id() {
                return "realm.token";
            }

            @Override
            public RuleElement element() {
                return RuleElement.REALM;
            }

            @Override
            public Severity severity() {
                return Severity.REQUIRED;
            }

            @Override
            public String message() {
                return "Short tokens.";
            }

            @Override
            public boolean appliesTo(final ElementKeys keys) {
                return true;
            }

            @Override
            public Outcome check(final ElementKeys keys, final RealmContext context) {
                return keys.get(KeyPath.parse("accessTokenLifespan")).equals(value("300"))
                        ? Outcome.PASSED
                        : Outcome.FAILED;
            }

            @Override
            public List<KeyChange> fixes(final ElementKeys keys) {
                return List.of(
                        new KeyChange(KeyPath.parse("ssoSessionIdleTimeout"), Optional.empty(), Optional.empty()),
                        set("accessTokenLifespan", Optional.empty(), "300"));
            }
        };
        FakeRealmDefinitions definitions = definitions(realm());

        PlannedFix fix = fixRealm(definitions, Rules.of(rule))
                .plan("demo", FixFilter.all())
                .fixes()
                .get(0);

        assertThat(fix.changes()).containsExactly(set("accessTokenLifespan", Optional.empty(), "300"));
        assertThat(fix.writes())
                .containsExactly(Map.entry(
                        new KeyTarget.Realm(REALM_FILE), List.of(set("accessTokenLifespan", Optional.empty(), "300"))));
    }
}
