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

import io.github.doriangrelu.keycloak.config.application.definition.port.RealmDefinitions;
import io.github.doriangrelu.keycloak.config.domain.definition.KeyTarget;
import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.RealmDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.DeclarativeRule;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.ElementKeys;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Fix;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyChange;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyValue;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Outcome;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Rule;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.RuleElement;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Severity;
import io.github.doriangrelu.keycloak.config.domain.environment.EnvironmentSelection;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * The fixes of the rule findings of a realm (ADR-015): planned from {@link CheckRealm}, then written in each file
 * concerned, the rules checked again afterwards. A fix is written as the rule deduces it: no default of a new
 * application type is added in the same pass.
 */
public final class FixRealm {

    private static final String REALM = "realm";

    /** A fix of an element, before its copies are merged: identical fixes of the copies of an element are one. */
    private record Candidate(
            RuleElement element,
            String identifier,
            String ruleId,
            Severity severity,
            List<KeyChange> changes,
            Optional<TypeChange> typeChange) {}

    private final RealmDefinitions definitions;
    private final CheckRealm checkRealm;
    private final RuleBook rules;

    public FixRealm(final RealmDefinitions definitions, final CheckRealm checkRealm, final RuleBook rules) {
        this.definitions = Objects.requireNonNull(definitions, "definitions");
        this.checkRealm = Objects.requireNonNull(checkRealm, "checkRealm");
        this.rules = Objects.requireNonNull(rules, "rules");
    }

    /** The plan, nothing written, the warnings about the elements Keycloak creates left out. */
    public FixPlan plan(final String folder, final FixFilter filter) {
        return plan(folder, filter, warning -> {});
    }

    /**
     * The plan, nothing written.
     *
     * @param warnings what the user must know about the roles and clients Keycloak creates
     * @throws UnknownRuleException when a rule of the filter is not in force, disabled ones being in force
     * @throws UnknownRealmFolderException when no folder has this name
     * @throws ReadOnlyRealmException when a file of the realm cannot be read before rendering
     * @throws UnformattedFileException when a file a fix writes is not formatted yet
     */
    public FixPlan plan(final String folder, final FixFilter filter, final Consumer<String> warnings) {
        FixPlan plan = compute(folder, filter, warnings);
        refuseUnformatted(folder, plan.fixes());
        return plan;
    }

    /**
     * Writes the fixes chosen, each file once, then checks the rules again.
     *
     * @param chosen fixes of a plan; none writes nothing
     * @throws ReadOnlyRealmException when a file of the realm cannot be read before rendering
     * @throws UnformattedFileException when a file a fix writes is not formatted yet
     * @throws RealmFilesChangedException when a fix chosen is no longer planned as it is: the files changed since
     */
    public FixResult apply(final String folder, final List<PlannedFix> chosen) {
        if (chosen.isEmpty()) {
            return new FixResult(List.of(), 0, remaining(folder));
        }
        Set<String> ruleIds = chosen.stream().map(PlannedFix::ruleId).collect(Collectors.toSet());
        // the warnings were told with the plan
        FixPlan current = compute(folder, new FixFilter(Optional.empty(), ruleIds), warning -> {});
        if (!current.fixes().containsAll(chosen)) {
            throw new RealmFilesChangedException(folder);
        }
        refuseUnformatted(folder, chosen);
        Map<KeyTarget, List<KeyChange>> writes = new LinkedHashMap<>();
        for (PlannedFix fix : chosen) {
            fix.writes()
                    .forEach((target, changes) -> writes.computeIfAbsent(target, ignored -> new ArrayList<>())
                            .addAll(changes));
        }
        List<String> files = this.definitions.changeKeys(folder, writes);
        return new FixResult(files, chosen.size(), remaining(folder));
    }

    private int remaining(final String folder) {
        return this.checkRealm.check(folder, warning -> {}).failures();
    }

    private FixPlan compute(final String folder, final FixFilter filter, final Consumer<String> warnings) {
        Set<String> known = this.rules.rules().rules().stream().map(Rule::id).collect(Collectors.toSet());
        filter.ruleIds().stream()
                .sorted()
                .filter(id -> !known.contains(id))
                .findFirst()
                .ifPresent(id -> {
                    throw new UnknownRuleException(id);
                });
        RealmDefinition realm =
                this.definitions.load(folder).orElseThrow(() -> new UnknownRealmFolderException(folder));
        if (realm.isReadOnly()) {
            throw new ReadOnlyRealmException(realm.unreadableFiles().getFirst());
        }
        RealmExamination examination = this.checkRealm.check(folder, warnings);
        List<PlannedFix> fixes = new ArrayList<>();
        Set<ByHand> byHand = new LinkedHashSet<>();

        Map<String, ElementKeys> realmKeysByFile = this.definitions.realmKeysByFile(folder);
        Optional<String> realmFile = this.definitions.realmFile(folder);
        for (Fix fix : examination.realm()) {
            if (!kept(fix, filter)) {
                continue;
            }
            List<KeyChange> changes = effectiveChanges(fix);
            Optional<Map<KeyTarget, List<KeyChange>>> writes =
                    changes.isEmpty() ? Optional.empty() : realmWrites(changes, realmKeysByFile, realmFile);
            if (writes.isEmpty()) {
                byHand.add(new ByHand(REALM, fix.finding()));
            } else {
                fixes.add(new PlannedFix(
                        REALM,
                        fix.finding().ruleId(),
                        fix.finding().severity(),
                        changes,
                        writes.get(),
                        Optional.empty()));
            }
        }

        Map<Origin, ElementKeys> elementKeys = this.definitions.elementKeys(folder);
        Map<Candidate, Map<KeyTarget, List<KeyChange>>> candidates = new LinkedHashMap<>();
        for (ElementExamination element : examination.elements()) {
            for (Fix fix : element.fixes()) {
                if (!kept(fix, filter)) {
                    continue;
                }
                List<KeyChange> changes = effectiveChanges(fix);
                if (changes.isEmpty()) {
                    byHand.add(new ByHand(element.identifier(), fix.finding()));
                    continue;
                }
                Optional<TypeChange> typeChange = element.element() == RuleElement.CLIENT
                        ? typeChange(elementKeys.getOrDefault(element.origin(), ElementKeys.empty()), changes)
                        : Optional.empty();
                Candidate candidate = new Candidate(
                        element.element(),
                        element.identifier(),
                        fix.finding().ruleId(),
                        fix.finding().severity(),
                        changes,
                        typeChange);
                candidates
                        .computeIfAbsent(candidate, ignored -> new LinkedHashMap<>())
                        .put(new KeyTarget.Element(element.origin()), changes);
            }
        }
        candidates.forEach((candidate, writes) -> fixes.add(new PlannedFix(
                candidate.identifier(),
                candidate.ruleId(),
                candidate.severity(),
                candidate.changes(),
                writes,
                candidate.typeChange())));
        return new FixPlan(fixes, List.copyOf(byHand));
    }

    /** A non-conformity the filter keeps; the values a placeholder keeps from checking are not listed. */
    private static boolean kept(final Fix fix, final FixFilter filter) {
        return fix.finding().outcome() == Outcome.FAILED && filter.keeps(fix.finding());
    }

    /** The changes of a fixable finding that change their key; none for a finding to fix by hand. */
    private static List<KeyChange> effectiveChanges(final Fix fix) {
        if (!fix.fixable()) {
            return List.of();
        }
        return fix.changes().stream()
                .filter(change -> !change.before().equals(change.after()))
                .toList();
    }

    /**
     * Each change goes to every file whose top-level keys hold its key, environment files included, each holding the
     * value the change replaces (absent for a key held through its top-level object) and no placeholder; a key set that no
     * file without environment holds also goes to the realm file, so that every environment gets it. A nested key goes
     * to the files of its top-level object rather than create a second one in the realm file. Empty, the finding fixed by hand,
     * when a change has no file to go to or a file holds another value or a placeholder.
     */
    private static Optional<Map<KeyTarget, List<KeyChange>>> realmWrites(
            final List<KeyChange> changes,
            final Map<String, ElementKeys> realmKeysByFile,
            final Optional<String> realmFile) {
        Map<KeyTarget, List<KeyChange>> writes = new LinkedHashMap<>();
        for (KeyChange change : changes) {
            Set<String> files = new LinkedHashSet<>();
            for (Map.Entry<String, ElementKeys> entry : realmKeysByFile.entrySet()) {
                if (!holds(entry.getValue(), change.key())) {
                    continue;
                }
                // the change is shown with the value of the merged view: a file that holds another value, or a
                // placeholder, would be overwritten unseen
                Optional<KeyValue> own = entry.getValue().get(change.key());
                if (own.map(KeyValue::isTemplated).orElse(false) || !own.equals(change.before())) {
                    return Optional.empty();
                }
                files.add(entry.getKey());
            }
            boolean heldOutsideEnvironments = files.stream()
                    .anyMatch(file -> EnvironmentSelection.environmentOf(file).isEmpty());
            if (change.after().isPresent() && !heldOutsideEnvironments) {
                realmFile.ifPresent(files::add);
            }
            if (files.isEmpty()) {
                return Optional.empty();
            }
            files.forEach(file -> writes.computeIfAbsent(new KeyTarget.Realm(file), ignored -> new ArrayList<>())
                    .add(change));
        }
        return Optional.of(writes);
    }

    /** A file holds a key it writes, and a nested key when it writes any key of the same top-level object. */
    private static boolean holds(final ElementKeys keys, final KeyPath key) {
        if (keys.get(key).isPresent()) {
            return true;
        }
        if (key.segments().size() == 1) {
            return false;
        }
        String object = key.segments().getFirst();
        return keys.values().keySet().stream()
                .anyMatch(written -> written.segments().getFirst().equals(object));
    }

    private static Optional<TypeChange> typeChange(final ElementKeys keys, final List<KeyChange> changes) {
        TypeChange change = new TypeChange(
                DeclarativeRule.applicationTypeOf(keys), DeclarativeRule.applicationTypeOf(keys.changed(changes)));
        return change.before() == change.after() ? Optional.empty() : Optional.of(change);
    }

    private void refuseUnformatted(final String folder, final List<PlannedFix> fixes) {
        List<String> unformatted = this.definitions.unformattedFiles(folder);
        fixes.stream()
                .flatMap(fix -> fix.files().stream())
                .filter(unformatted::contains)
                .findFirst()
                .ifPresent(file -> {
                    throw new UnformattedFileException(file);
                });
    }
}
