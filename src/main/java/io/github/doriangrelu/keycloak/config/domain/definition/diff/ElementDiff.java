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

package io.github.doriangrelu.keycloak.config.domain.definition.diff;

import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * The result of comparing an element in the files with the same element in Keycloak.
 *
 * @param onlyInKeycloak keys Keycloak has (normalized view) that the files do not have
 * @param onlyInFiles keys the files have that Keycloak (raw view) does not have
 * @param different keys on both sides with another value
 * @param notCompared keys of the files that cannot be compared, or secrets
 */
public record ElementDiff(
        List<Entry> onlyInKeycloak,
        List<Entry> onlyInFiles,
        List<Difference> different,
        List<NotCompared> notCompared) {

    private static final Comparator<KeyPath> BY_KEY = Comparator.comparing(KeyPath::toString);

    public ElementDiff {
        onlyInKeycloak = List.copyOf(onlyInKeycloak);
        onlyInFiles = List.copyOf(onlyInFiles);
        different = List.copyOf(different);
        notCompared = List.copyOf(notCompared);
    }

    /** A key with its value (never a secret's content). */
    public record Entry(KeyPath key, ComparableValue value) {}

    /** A key whose value differs between the files and Keycloak. */
    public record Difference(KeyPath key, ComparableValue files, ComparableValue keycloak) {}

    /**
     * A key that is not compared.
     *
     * @param reason {@code a secret} or {@code variable 'x' has no value}
     */
    public record NotCompared(KeyPath key, String reason) {}

    /**
     * Compares the files' view with Keycloak's two views. A key of the files is looked up in the raw view (a default
     * written in the files is not missing from Keycloak); the keys only Keycloak has are those of the normalized view.
     *
     * <p>The normalized keys must be a subset of the raw keys. If not, a normalized key absent from the files is still
     * listed as only in Keycloak, and a key of the files is only ever looked up in the raw view. A Keycloak-side
     * {@code Unresolved} value is treated as a secret everywhere: never printed, its variable name included. A list of
     * named objects follows the same rule object by object: an object only in the raw view is left out.
     */
    public static ElementDiff compare(
            final ComparableKeys files, final ComparableKeys keycloakRaw, final ComparableKeys keycloakNormalized) {
        List<Entry> onlyInKeycloak = new ArrayList<>();
        List<Entry> onlyInFiles = new ArrayList<>();
        List<Difference> different = new ArrayList<>();
        List<NotCompared> notCompared = new ArrayList<>();

        for (Map.Entry<KeyPath, ComparableValue> entry : files.values().entrySet()) {
            KeyPath key = entry.getKey();
            ComparableValue inFiles = entry.getValue();
            ComparableValue raw = keycloakRaw.values().get(key);
            if (inFiles instanceof ComparableValue.Unresolved unresolved) {
                notCompared.add(new NotCompared(key, "variable '" + unresolved.variable() + "' has no value"));
            } else if (inFiles instanceof ComparableValue.Secret || isHidden(raw)) {
                notCompared.add(new NotCompared(key, "a secret"));
            } else if (raw == null) {
                onlyInFiles.add(new Entry(key, inFiles));
            } else if (!same(inFiles, raw, keycloakNormalized.values().get(key))) {
                different.add(new Difference(key, inFiles, raw));
            }
        }
        for (Map.Entry<KeyPath, ComparableValue> entry :
                keycloakNormalized.values().entrySet()) {
            if (!files.values().containsKey(entry.getKey())) {
                ComparableValue value = entry.getValue() instanceof ComparableValue.Unresolved
                        ? new ComparableValue.Secret()
                        : entry.getValue();
                onlyInKeycloak.add(new Entry(entry.getKey(), value));
            }
        }

        onlyInKeycloak.sort(Comparator.comparing(Entry::key, BY_KEY));
        onlyInFiles.sort(Comparator.comparing(Entry::key, BY_KEY));
        different.sort(Comparator.comparing(Difference::key, BY_KEY));
        notCompared.sort(Comparator.comparing(NotCompared::key, BY_KEY));
        return new ElementDiff(onlyInKeycloak, onlyInFiles, different, notCompared);
    }

    /**
     * Whether a value of the files is the one of Keycloak. A list of named objects is compared object by object, as
     * the keys are: Keycloak's objects are those of the files and those of the normalized view; an object only in the
     * raw view (a built-in flow, a default client scope) is set by Keycloak and left out, as a default is.
     */
    private static boolean same(
            final ComparableValue inFiles, final ComparableValue raw, final ComparableValue normalized) {
        if (inFiles.equals(raw)) {
            return true;
        }
        if (!(inFiles instanceof ComparableValue.Block files) || !(raw instanceof ComparableValue.Block keycloak)) {
            return false;
        }
        if (files.leaves().isPresent() && keycloak.leaves().isPresent()) {
            return covers(files.leaves().get(), keycloak.leaves().get());
        }
        if (files.items().isEmpty() || keycloak.items().isEmpty()) {
            return false;
        }
        Set<String> compared = new HashSet<>();
        files.items().get().forEach(item -> compared.add(item.identifier()));
        if (normalized instanceof ComparableValue.Block block) {
            block.items().ifPresent(items -> items.forEach(item -> compared.add(item.identifier())));
        }
        Map<String, ComparableValue.Block.Item> kept = new HashMap<>();
        keycloak.items().get().stream()
                .filter(item -> compared.contains(item.identifier()))
                .forEach(item -> kept.put(item.identifier(), item));
        if (kept.size() != files.items().get().size()) {
            return false;
        }
        return files.items().get().stream()
                .allMatch(item -> kept.containsKey(item.identifier())
                        && covers(item.leaves(), kept.get(item.identifier()).leaves()));
    }

    /**
     * Whether every leaf the files write has the same value in Keycloak: a leaf only Keycloak has (a default it
     * serializes, such as {@code consentRequired}) is not compared.
     */
    private static boolean covers(final Map<String, String> files, final Map<String, String> keycloak) {
        return files.entrySet().stream().allMatch(leaf -> leaf.getValue().equals(keycloak.get(leaf.getKey())));
    }

    private static boolean isHidden(final ComparableValue value) {
        return value instanceof ComparableValue.Secret || value instanceof ComparableValue.Unresolved;
    }

    /** True when there is nothing to list, not even a key that was not compared. */
    public boolean noDifference() {
        return this.onlyInKeycloak.isEmpty()
                && this.onlyInFiles.isEmpty()
                && this.different.isEmpty()
                && this.notCompared.isEmpty();
    }

    /**
     * The output: the header, then the sections that are not empty, or {@code No difference}.
     *
     * @param ref the element
     * @param target the target Keycloak
     * @param folder the folder of the files
     */
    public List<String> lines(final ElementRef ref, final String target, final String folder) {
        List<String> lines = new ArrayList<>();
        lines.add(ref.label() + " on " + target + ", compared with the files of '" + folder + "':");
        if (noDifference()) {
            lines.add("No difference");
            return lines;
        }
        section(lines, "In Keycloak, not in the files:", this.onlyInKeycloak, ElementDiff::entry);
        section(lines, "In the files, not in Keycloak:", this.onlyInFiles, ElementDiff::entry);
        section(lines, "Different:", this.different, ElementDiff::difference);
        section(lines, "Not compared:", this.notCompared, item -> item.key() + " (" + item.reason() + ")");
        return lines;
    }

    private static <T> void section(
            final List<String> lines, final String title, final List<T> items, final Function<T, String> text) {
        if (items.isEmpty()) {
            return;
        }
        lines.add(title);
        items.forEach(item -> lines.add("  " + text.apply(item)));
    }

    private static String entry(final Entry entry) {
        return entry.key() + ": " + entry.value().display();
    }

    private static String difference(final Difference difference) {
        if (difference.files() instanceof ComparableValue.Block
                || difference.keycloak() instanceof ComparableValue.Block) {
            return difference.key() + ": different";
        }
        return difference.key() + ": files " + difference.files().display() + " | Keycloak "
                + difference.keycloak().display();
    }
}
