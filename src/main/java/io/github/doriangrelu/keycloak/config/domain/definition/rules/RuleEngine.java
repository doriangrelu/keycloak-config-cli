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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Applies the rules to an element: the defaults to propose, the verdict on an edit, the report on an element. */
public final class RuleEngine {

    private final RuleSet rules;

    public RuleEngine(final RuleSet rules) {
        this.rules = rules;
    }

    /** Whether the rule is part of the rule set and not switched off for the element. */
    public boolean isActive(final String ruleId, final String elementId) {
        return this.rules.rules().stream().anyMatch(rule -> rule.id().equals(ruleId))
                && !this.rules.isDisabled(ruleId, elementId);
    }

    /**
     * The values the active rules propose for an element, without the keys it already has. For a same key the last
     * rule in the order of the rule set wins (built-in, Java, organisation). A rule whose condition holds only once
     * other defaults are proposed (a failure factor only matters when the brute force protection is on) is taken into
     * account: the defaults are computed again, from the element completed with the previous round's defaults, until
     * they no longer change. Each round applies every applying rule in the order of the rule set, last one wins, so
     * the precedence is the same in every round; a default whose condition no longer holds is withdrawn. The rounds
     * are bounded by the number of rules plus one: on a cycle (defaults that switch each other off), the result of the
     * last round is kept.
     */
    public ElementKeys defaults(final RuleElement element, final ElementKeys keys) {
        List<Rule> active = active(element, identifierOf(element, keys));
        Map<KeyPath, KeyValue> proposed = Map.of();
        for (int round = 0; round <= active.size(); round++) {
            ElementKeys current = keys.with(new ElementKeys(proposed));
            Map<KeyPath, KeyValue> next = new LinkedHashMap<>();
            for (Rule rule : active) {
                if (rule.appliesTo(current)) {
                    next.putAll(rule.defaults().values());
                }
            }
            next.keySet().removeAll(keys.values().keySet());
            boolean stable = next.equals(proposed);
            proposed = next;
            if (stable) {
                break;
            }
        }
        return new ElementKeys(proposed);
    }

    /**
     * Checks an edit. A required failure blocks when the edit introduces it: the element is new, or the rule did not
     * apply to the element before, or it did not fail. Otherwise it is only a reminder.
     */
    public Verdict check(
            final RuleElement element,
            final Optional<ElementKeys> before,
            final ElementKeys after,
            final RealmContext context) {
        List<Finding> blocking = new ArrayList<>();
        List<Finding> reminders = new ArrayList<>();
        List<Finding> advice = new ArrayList<>();
        List<Finding> unverifiable = new ArrayList<>();
        for (Rule rule : active(element, identifierOf(element, after))) {
            if (!rule.appliesTo(after)) {
                continue;
            }
            Outcome outcome = rule.check(after, context);
            Finding finding = new Finding(rule.id(), rule.severity(), rule.message(), outcome);
            if (outcome == Outcome.UNVERIFIABLE) {
                unverifiable.add(finding);
            } else if (outcome == Outcome.FAILED && rule.severity() == Severity.ADVICE) {
                advice.add(finding);
            } else if (outcome == Outcome.FAILED) {
                if (failedBefore(rule, before, context)) {
                    reminders.add(finding);
                } else {
                    blocking.add(finding);
                }
            }
        }
        return new Verdict(blocking, reminders, advice, unverifiable);
    }

    /** The non-conformities of an element as it is, the required ones first. */
    public List<Finding> report(final RuleElement element, final ElementKeys keys, final RealmContext context) {
        List<Finding> required = new ArrayList<>();
        List<Finding> advice = new ArrayList<>();
        for (Rule rule : active(element, identifierOf(element, keys))) {
            if (rule.appliesTo(keys) && rule.check(keys, context) == Outcome.FAILED) {
                Finding finding = new Finding(rule.id(), rule.severity(), rule.message(), Outcome.FAILED);
                (rule.severity() == Severity.REQUIRED ? required : advice).add(finding);
            }
        }
        required.addAll(advice);
        return List.copyOf(required);
    }

    /**
     * The active rules that apply to an element as it is but cannot be checked on it, a placeholder standing for a
     * value they test; in the order of the rule set.
     */
    public List<Finding> unverifiable(final RuleElement element, final ElementKeys keys, final RealmContext context) {
        List<Finding> unverifiable = new ArrayList<>();
        for (Rule rule : active(element, identifierOf(element, keys))) {
            if (rule.appliesTo(keys) && rule.check(keys, context) == Outcome.UNVERIFIABLE) {
                unverifiable.add(new Finding(rule.id(), rule.severity(), rule.message(), Outcome.UNVERIFIABLE));
            }
        }
        return List.copyOf(unverifiable);
    }

    /**
     * The non-conformities of an element as it is, each with its fix: the required failures, then the advice, then the
     * rules a placeholder keeps from checking (without fix); in the order of the rule set. A fix is kept only if the
     * element so changed passes the rule; otherwise the finding is by hand (no change).
     */
    public List<Fix> examine(final RuleElement element, final ElementKeys keys, final RealmContext context) {
        List<Fix> required = new ArrayList<>();
        List<Fix> advice = new ArrayList<>();
        for (Rule rule : active(element, identifierOf(element, keys))) {
            if (rule.appliesTo(keys) && rule.check(keys, context) == Outcome.FAILED) {
                Finding finding = new Finding(rule.id(), rule.severity(), rule.message(), Outcome.FAILED);
                (rule.severity() == Severity.REQUIRED ? required : advice)
                        .add(new Fix(finding, verifiedFixes(rule, keys, context)));
            }
        }
        List<Fix> fixes = new ArrayList<>(required);
        fixes.addAll(advice);
        for (Finding finding : unverifiable(element, keys, context)) {
            fixes.add(new Fix(finding, List.of()));
        }
        return List.copyOf(fixes);
    }

    private static List<KeyChange> verifiedFixes(final Rule rule, final ElementKeys keys, final RealmContext context) {
        List<KeyChange> changes = rule.fixes(keys);
        if (changes.isEmpty() || rule.check(keys.changed(changes), context) != Outcome.PASSED) {
            return List.of();
        }
        return changes;
    }

    private static boolean failedBefore(
            final Rule rule, final Optional<ElementKeys> before, final RealmContext context) {
        return before.isPresent()
                && rule.appliesTo(before.get())
                && rule.check(before.get(), context) == Outcome.FAILED;
    }

    private List<Rule> active(final RuleElement element, final Optional<String> elementId) {
        return this.rules.rules().stream()
                .filter(rule -> rule.element() == element)
                .filter(rule -> !this.rules.isDisabled(rule.id(), elementId))
                .toList();
    }

    private static Optional<String> identifierOf(final RuleElement element, final ElementKeys keys) {
        return keys.get(element.identifierKey())
                .filter(KeyValue.Scalar.class::isInstance)
                .map(value -> ((KeyValue.Scalar) value).value().raw());
    }
}
