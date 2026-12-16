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

import static org.assertj.core.api.Assertions.assertThat;

import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RuleEngineTest {

    private static final RealmContext CONTEXT = new RealmContext(null, Optional.empty(), BuiltIns.none());
    private static final KeyPath URIS = KeyPath.parse("redirectUris");
    private static final KeyPath PKCE = KeyPath.parse("attributes.\"pkce.code.challenge.method\"");
    private static final KeyPath CLIENT_ID = KeyPath.parse("clientId");

    private static KeyValue scalar(final String text) {
        return new KeyValue.Scalar(TemplatedValue.of(text));
    }

    private static DeclarativeRule noWildcard(final String id, final Severity severity) {
        return new DeclarativeRule(
                id,
                RuleElement.CLIENT,
                Optional.empty(),
                List.of(),
                ElementKeys.empty(),
                List.of(new Check(URIS, Operator.NONE_MATCHES, List.of("^\\*$"))),
                severity,
                "No wildcard.");
    }

    private static DeclarativeRule pkceDefault(final String id, final String value) {
        return new DeclarativeRule(
                id,
                RuleElement.CLIENT,
                Optional.empty(),
                List.of(),
                new ElementKeys(Map.of(PKCE, scalar(value))),
                List.of(),
                Severity.ADVICE,
                "Default.");
    }

    private static RuleEngine engine(final Rule... rules) {
        return new RuleEngine(RuleSet.of(List.of(rules), List.of(), OrganisationRules.none()));
    }

    private static ElementKeys uris(final String uri) {
        return new ElementKeys(
                Map.of(CLIENT_ID, scalar("app"), URIS, new KeyValue.Listed(List.of(TemplatedValue.of(uri)))));
    }

    @Test
    void aNewElementIsBlockedByAnyRequiredFailure() {
        Verdict verdict = engine(noWildcard("r", Severity.REQUIRED))
                .check(RuleElement.CLIENT, Optional.empty(), uris("*"), CONTEXT);

        assertThat(verdict.blocking()).extracting(Finding::ruleId).containsExactly("r");
        assertThat(verdict.allowsWriting()).isFalse();
    }

    @Test
    void aFailureAlreadyThereIsAReminder() {
        Verdict verdict = engine(noWildcard("r", Severity.REQUIRED))
                .check(RuleElement.CLIENT, Optional.of(uris("*")), uris("*"), CONTEXT);

        assertThat(verdict.reminders()).extracting(Finding::ruleId).containsExactly("r");
        assertThat(verdict.allowsWriting()).isTrue();
    }

    @Test
    void aFailureTheEditIntroducesBlocks() {
        Verdict verdict = engine(noWildcard("r", Severity.REQUIRED))
                .check(RuleElement.CLIENT, Optional.of(uris("https://a")), uris("*"), CONTEXT);

        assertThat(verdict.blocking()).hasSize(1);
        assertThat(verdict.reminders()).isEmpty();
    }

    @Test
    void anAdviceNeverBlocks() {
        Verdict verdict = engine(noWildcard("r", Severity.ADVICE))
                .check(RuleElement.CLIENT, Optional.empty(), uris("*"), CONTEXT);

        assertThat(verdict.advice()).hasSize(1);
        assertThat(verdict.allowsWriting()).isTrue();
    }

    @Test
    void anUnverifiableValueIsListedApart() {
        Verdict verdict = engine(noWildcard("r", Severity.REQUIRED))
                .check(RuleElement.CLIENT, Optional.empty(), uris("{{uri}}"), CONTEXT);

        assertThat(verdict.unverifiable()).hasSize(1);
        assertThat(verdict.unverifiable().get(0).outcome()).isEqualTo(Outcome.UNVERIFIABLE);
        assertThat(verdict.allowsWriting()).isTrue();
    }

    @Test
    void aDisabledRuleIsSkipped() {
        OrganisationRules organisation =
                new OrganisationRules(List.of(), List.of(new Disablement("r", Set.of("app"), "Legacy")));
        RuleEngine engine =
                new RuleEngine(RuleSet.of(List.of(noWildcard("r", Severity.REQUIRED)), List.of(), organisation));

        Verdict verdict = engine.check(RuleElement.CLIENT, Optional.empty(), uris("*"), CONTEXT);

        assertThat(verdict.blocking()).isEmpty();
        assertThat(engine.report(RuleElement.CLIENT, uris("*"), CONTEXT)).isEmpty();
    }

    @Test
    void defaultsSkipKeysAlreadyThere() {
        RuleEngine engine = engine(pkceDefault("d", "S256"));

        assertThat(engine.defaults(RuleElement.CLIENT, ElementKeys.empty()).values())
                .containsOnlyKeys(PKCE);
        assertThat(engine.defaults(RuleElement.CLIENT, new ElementKeys(Map.of(PKCE, scalar("plain"))))
                        .values())
                .isEmpty();
    }

    @Test
    void aDefaultWhoseConditionHoldsOnlyOnceAnotherDefaultIsProposedIsProposedToo() {
        KeyPath guard = KeyPath.parse("guard");
        KeyPath dependent = KeyPath.parse("dependent");
        DeclarativeRule dependentRule = new DeclarativeRule(
                "dependent",
                RuleElement.CLIENT,
                Optional.empty(),
                List.of(new Check(guard, Operator.EQUALS, List.of("true"))),
                new ElementKeys(Map.of(dependent, scalar("5"))),
                List.of(),
                Severity.ADVICE,
                "Dependent.");
        DeclarativeRule guardRule = new DeclarativeRule(
                "guard",
                RuleElement.CLIENT,
                Optional.empty(),
                List.of(),
                new ElementKeys(Map.of(guard, scalar("true"))),
                List.of(),
                Severity.ADVICE,
                "Guard.");

        // The dependent rule comes first in the order of the rules: it applies in a further round
        assertThat(engine(dependentRule, guardRule)
                        .defaults(RuleElement.CLIENT, ElementKeys.empty())
                        .values())
                .containsOnlyKeys(guard, dependent);
        // The guard is written as false: the dependent default is not proposed
        assertThat(engine(dependentRule, guardRule)
                        .defaults(RuleElement.CLIENT, new ElementKeys(Map.of(guard, scalar("false"))))
                        .values())
                .isEmpty();
    }

    private static DeclarativeRule defaultWhen(
            final String id, final KeyPath guard, final KeyPath key, final String value) {
        return new DeclarativeRule(
                id,
                RuleElement.CLIENT,
                Optional.empty(),
                guard == null ? List.of() : List.of(new Check(guard, Operator.EQUALS, List.of("true"))),
                new ElementKeys(Map.of(key, scalar(value))),
                List.of(),
                Severity.ADVICE,
                id);
    }

    private static ElementKeys organisationDefaults(
            final List<Rule> base, final List<Rule> organisation, final ElementKeys keys) {
        return new RuleEngine(RuleSet.of(base, List.of(), new OrganisationRules(organisation, List.of())))
                .defaults(RuleElement.CLIENT, keys);
    }

    @Test
    void theOrganisationOverridesAChainedBuiltInDefault() {
        KeyPath guard = KeyPath.parse("guard");
        KeyPath factor = KeyPath.parse("factor");
        List<Rule> base =
                List.of(defaultWhen("base-factor", guard, factor, "5"), defaultWhen("base-guard", null, guard, "true"));
        List<Rule> organisation = List.of(defaultWhen("org-factor", guard, factor, "3"));

        ElementKeys defaults = organisationDefaults(base, organisation, ElementKeys.empty());

        assertThat(defaults.get(factor)).contains(scalar("3"));
        assertThat(defaults.get(guard)).contains(scalar("true"));
    }

    @Test
    void anOrganisationRuleThatAppliesInALaterRoundOverridesAKeyOfAnEarlierRound() {
        KeyPath guard = KeyPath.parse("guard");
        KeyPath policy = KeyPath.parse("policy");
        List<Rule> base =
                List.of(defaultWhen("base-policy", null, policy, "base"), defaultWhen("g", null, guard, "true"));
        List<Rule> organisation = List.of(defaultWhen("org-policy", guard, policy, "org"));

        assertThat(organisationDefaults(base, organisation, ElementKeys.empty()).get(policy))
                .contains(scalar("org"));
    }

    @Test
    void aDefaultThatTurnsALaterConditionFalseIsNotApplied() {
        KeyPath guard = KeyPath.parse("guard");
        KeyPath dependent = KeyPath.parse("dependent");
        // The guard default is "false": the dependent rule, which needs "true", never applies
        List<Rule> rules =
                List.of(defaultWhen("dependent", guard, dependent, "x"), defaultWhen("g", null, guard, "false"));

        assertThat(organisationDefaults(rules, List.of(), ElementKeys.empty()).values())
                .containsOnlyKeys(guard);
    }

    @Test
    void aCycleOfDefaultsEndsAndKeepsTheLastRound() {
        KeyPath a = KeyPath.parse("a");
        KeyPath b = KeyPath.parse("b");
        // b flips a when it is on, a flips b when it is off: no fixed point
        DeclarativeRule setA = defaultWhen("set-a", b, a, "true");
        DeclarativeRule unsetB = new DeclarativeRule(
                "set-b",
                RuleElement.CLIENT,
                Optional.empty(),
                List.of(new Check(a, Operator.EQUALS, List.of("true"))),
                new ElementKeys(Map.of(b, scalar("false"))),
                List.of(),
                Severity.ADVICE,
                "b");
        DeclarativeRule seedB = defaultWhen("seed-b", null, b, "true");

        // traced: the rounds go {b: true}, {b: true, a: true}, {b: false, a: true}, {b: false}; 3 rules, 3 rounds kept
        ElementKeys defaults = organisationDefaults(List.of(seedB, setA, unsetB), List.of(), ElementKeys.empty());

        assertThat(defaults.values()).containsOnlyKeys(b);
        assertThat(defaults.get(b)).contains(scalar("false"));
    }

    @Test
    void theOrganisationDefaultWins() {
        RuleSet set = RuleSet.of(
                List.of(pkceDefault("base", "S256")),
                List.of(),
                new OrganisationRules(List.of(pkceDefault("org", "plain")), List.of()));

        ElementKeys defaults = new RuleEngine(set).defaults(RuleElement.CLIENT, ElementKeys.empty());

        assertThat(defaults.get(PKCE)).contains(scalar("plain"));
    }

    @Test
    void reportListsRequiredBeforeAdviceAndSkipsUnverifiable() {
        RuleEngine engine = engine(noWildcard("advice", Severity.ADVICE), noWildcard("required", Severity.REQUIRED));

        assertThat(engine.report(RuleElement.CLIENT, uris("*"), CONTEXT))
                .extracting(Finding::ruleId)
                .containsExactly("required", "advice");
        assertThat(engine.report(RuleElement.CLIENT, uris("{{x}}"), CONTEXT)).isEmpty();
    }

    @Test
    void unverifiableListsTheActiveRulesAPlaceholderKeepsFromChecking() {
        RuleEngine engine = engine(noWildcard("first", Severity.ADVICE), noWildcard("second", Severity.REQUIRED));

        List<Finding> unverifiable = engine.unverifiable(RuleElement.CLIENT, uris("{{x}}"), CONTEXT);

        assertThat(unverifiable).extracting(Finding::ruleId).containsExactly("first", "second");
        assertThat(unverifiable).extracting(Finding::outcome).containsOnly(Outcome.UNVERIFIABLE);
        assertThat(engine.unverifiable(RuleElement.CLIENT, uris("*"), CONTEXT)).isEmpty();
        assertThat(engine.unverifiable(RuleElement.ROLE, uris("{{x}}"), CONTEXT))
                .isEmpty();
    }

    @Test
    void unverifiableSkipsADisabledRule() {
        OrganisationRules organisation =
                new OrganisationRules(List.of(), List.of(new Disablement("r", Set.of("app"), "Legacy")));
        RuleEngine engine =
                new RuleEngine(RuleSet.of(List.of(noWildcard("r", Severity.REQUIRED)), List.of(), organisation));

        assertThat(engine.unverifiable(RuleElement.CLIENT, uris("{{x}}"), CONTEXT))
                .isEmpty();
    }

    @Test
    void aRuleOfTheSetIsActive() {
        assertThat(engine(noWildcard("r", Severity.REQUIRED)).isActive("r", "x"))
                .isTrue();
    }

    @Test
    void anUnknownRuleIsNotActive() {
        assertThat(engine(noWildcard("r", Severity.REQUIRED)).isActive("other", "x"))
                .isFalse();
    }

    @Test
    void aDisabledRuleIsNotActive() {
        OrganisationRules organisation =
                new OrganisationRules(List.of(), List.of(new Disablement("r", Set.of(), "Managed elsewhere.")));
        RuleEngine engine =
                new RuleEngine(RuleSet.of(List.of(noWildcard("r", Severity.REQUIRED)), List.of(), organisation));

        assertThat(engine.isActive("r", "x")).isFalse();
    }

    @Test
    void aRuleDisabledForAnElementIsInactiveForThatElementOnly() {
        OrganisationRules organisation =
                new OrganisationRules(List.of(), List.of(new Disablement("r", Set.of("legacy"), "Legacy.")));
        RuleEngine engine =
                new RuleEngine(RuleSet.of(List.of(noWildcard("r", Severity.REQUIRED)), List.of(), organisation));

        assertThat(engine.isActive("r", "legacy")).isFalse();
        assertThat(engine.isActive("r", "other")).isTrue();
    }

    private static DeclarativeRule mustBeTrue(final String id, final Severity severity) {
        return new DeclarativeRule(
                id,
                RuleElement.CLIENT,
                Optional.empty(),
                List.of(),
                ElementKeys.empty(),
                List.of(new Check(KeyPath.parse("flag"), Operator.EQUALS, List.of("true"))),
                severity,
                "Flag on.");
    }

    private static ElementKeys flag(final String value) {
        return new ElementKeys(Map.of(CLIENT_ID, scalar("app"), KeyPath.parse("flag"), scalar(value)));
    }

    /** A rule whose proposed fix does not make it pass. */
    private static final class StubbornRule implements Rule {
        @Override
        public String id() {
            return "stubborn";
        }

        @Override
        public RuleElement element() {
            return RuleElement.CLIENT;
        }

        @Override
        public Severity severity() {
            return Severity.REQUIRED;
        }

        @Override
        public String message() {
            return "Stubborn.";
        }

        @Override
        public boolean appliesTo(final ElementKeys keys) {
            return true;
        }

        @Override
        public Outcome check(final ElementKeys keys, final RealmContext context) {
            return keys.get(KeyPath.parse("flag")).equals(Optional.of(scalar("true")))
                    ? Outcome.PASSED
                    : Outcome.FAILED;
        }

        @Override
        public List<KeyChange> fixes(final ElementKeys keys) {
            return List.of(
                    KeyChange.set(KeyPath.parse("flag"), keys.get(KeyPath.parse("flag")), scalar("still-wrong")));
        }
    }

    @Test
    void examineGivesTheFixOfAFailedRule() {
        List<Fix> fixes =
                engine(mustBeTrue("r", Severity.REQUIRED)).examine(RuleElement.CLIENT, flag("false"), CONTEXT);

        assertThat(fixes).hasSize(1);
        assertThat(fixes.get(0).fixable()).isTrue();
        assertThat(fixes.get(0).finding().ruleId()).isEqualTo("r");
        assertThat(fixes.get(0).changes())
                .containsExactly(KeyChange.set(KeyPath.parse("flag"), Optional.of(scalar("false")), scalar("true")));
    }

    @Test
    void aFixThatDoesNotMakeTheRulePassIsDropped() {
        List<Fix> fixes = engine(new StubbornRule()).examine(RuleElement.CLIENT, flag("false"), CONTEXT);

        assertThat(fixes).hasSize(1);
        assertThat(fixes.get(0).changes()).isEmpty();
        assertThat(fixes.get(0).fixable()).isFalse();
    }

    @Test
    void aDisabledRuleGivesNeitherFindingNorFix() {
        OrganisationRules everyone =
                new OrganisationRules(List.of(), List.of(new Disablement("r", Set.of(), "Managed elsewhere.")));
        OrganisationRules forApp =
                new OrganisationRules(List.of(), List.of(new Disablement("r", Set.of("app"), "Legacy.")));

        for (OrganisationRules organisation : List.of(everyone, forApp)) {
            RuleEngine engine =
                    new RuleEngine(RuleSet.of(List.of(mustBeTrue("r", Severity.REQUIRED)), List.of(), organisation));

            assertThat(engine.examine(RuleElement.CLIENT, flag("false"), CONTEXT))
                    .isEmpty();
        }
    }

    @Test
    void unverifiableRulesComeLastWithoutFix() {
        RuleEngine engine = engine(noWildcard("placeholder", Severity.REQUIRED), mustBeTrue("flag", Severity.ADVICE));
        ElementKeys keys = new ElementKeys(Map.of(
                CLIENT_ID,
                scalar("app"),
                URIS,
                new KeyValue.Listed(List.of(TemplatedValue.of("{{uri}}"))),
                KeyPath.parse("flag"),
                scalar("false")));

        List<Fix> fixes = engine.examine(RuleElement.CLIENT, keys, CONTEXT);

        assertThat(fixes).extracting(fix -> fix.finding().ruleId()).containsExactly("flag", "placeholder");
        assertThat(fixes.get(1).finding().outcome()).isEqualTo(Outcome.UNVERIFIABLE);
        assertThat(fixes.get(1).changes()).isEmpty();
        assertThat(fixes.get(1).fixable()).isFalse();
    }

    @Test
    void requiredComesBeforeAdvice() {
        RuleEngine engine = engine(mustBeTrue("advice", Severity.ADVICE), mustBeTrue("required", Severity.REQUIRED));

        assertThat(engine.examine(RuleElement.CLIENT, flag("false"), CONTEXT))
                .extracting(fix -> fix.finding().ruleId())
                .containsExactly("required", "advice");
    }

    @Test
    void aPassingRuleIsNotListed() {
        assertThat(engine(mustBeTrue("r", Severity.REQUIRED)).examine(RuleElement.CLIENT, flag("true"), CONTEXT))
                .isEmpty();
    }

    @Test
    void aRuleThatDoesNotApplyGivesNeitherFindingNorFix() {
        Rule notApplicable = new Rule() {
            @Override
            public String id() {
                return "elsewhere";
            }

            @Override
            public RuleElement element() {
                return RuleElement.CLIENT;
            }

            @Override
            public Severity severity() {
                return Severity.REQUIRED;
            }

            @Override
            public String message() {
                return "Elsewhere.";
            }

            @Override
            public boolean appliesTo(final ElementKeys keys) {
                return false;
            }

            @Override
            public Outcome check(final ElementKeys keys, final RealmContext context) {
                return Outcome.FAILED;
            }
        };

        assertThat(engine(notApplicable).examine(RuleElement.CLIENT, flag("false"), CONTEXT))
                .isEmpty();
    }
}
