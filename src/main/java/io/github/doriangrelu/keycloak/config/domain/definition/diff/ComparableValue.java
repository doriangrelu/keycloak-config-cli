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

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * The value of a key in a view: what is compared, and how it is written in the output.
 *
 * <p>Contract: both views must give the same shape for a key, derived from the key name only. A {@link Scalar} never
 * equals a {@link Values}, even with the same text.
 */
public sealed interface ComparableValue {

    /** The value on one line, written as YAML would; a block and a secret show no content. */
    String display();

    /** A simple value. */
    record Scalar(String value) implements ComparableValue {
        @Override
        public String display() {
            return yaml(this.value, false);
        }
    }

    /**
     * A list of simple values.
     *
     * @param ordered whether the order counts; when not, the lists are compared as sets (order and duplicates are
     *     ignored, as Keycloak stores them as sets); two ordered lists are compared in order
     */
    record Values(List<String> values, boolean ordered) implements ComparableValue {

        public Values {
            values = List.copyOf(values);
        }

        @Override
        public String display() {
            return this.values.stream().map(value -> yaml(value, true)).collect(Collectors.joining(", ", "[", "]"));
        }

        @Override
        public boolean equals(final Object other) {
            if (!(other instanceof Values that)) {
                return false;
            }
            if (this.ordered && that.ordered) {
                return this.values.equals(that.values);
            }
            return distinct(this.values).equals(distinct(that.values));
        }

        @Override
        public int hashCode() {
            return distinct(this.values).hashCode();
        }

        private static Set<String> distinct(final List<String> values) {
            return new TreeSet<>(values);
        }
    }

    /**
     * An object or a list of objects, compared on its canonical form (keys sorted) and never written.
     *
     * @param canonical the canonical form
     * @param items the objects of a list each named (by a name, an alias or a client id), sorted, which the comparison
     *     can take one by one; empty for an object, or a list with an object without a name
     */
    record Block(String canonical, Optional<List<Item>> items, Optional<Map<String, String>> leaves)
            implements ComparableValue {

        /**
         * An object of a list, by its identifier, in its canonical form.
         *
         * @param leaves the value of each leaf of the object, by its path in the object: what a comparison takes leaf by
         *     leaf
         */
        public record Item(String identifier, String canonical, Map<String, String> leaves) {
            public Item {
                Objects.requireNonNull(identifier, "identifier");
                Objects.requireNonNull(canonical, "canonical");
                leaves = Map.copyOf(leaves);
            }

            /** An object compared as a whole: its one leaf is its canonical form. */
            public Item(final String identifier, final String canonical) {
                this(identifier, canonical, Map.of("", canonical));
            }
        }

        /**
         * @param items see the record
         * @param leaves the value of each leaf of an object, by its path: what a comparison takes leaf by leaf; empty for
         *     a list
         */
        public Block {
            Objects.requireNonNull(canonical, "canonical");
            items = items.map(List::copyOf);
            leaves = leaves.map(Map::copyOf);
        }

        /** A block that is compared as a whole. */
        public Block(final String canonical) {
            this(canonical, Optional.empty(), Optional.empty());
        }

        /** A list of named objects, sorted as given: its canonical form is the list of theirs. */
        public static Block of(final List<Item> items) {
            String canonical = items.stream().map(Item::canonical).collect(Collectors.joining(",", "[", "]"));
            return new Block(canonical, Optional.of(items), Optional.empty());
        }

        /** An object, with the value of each of its leaves. */
        public static Block object(final String canonical, final Map<String, String> leaves) {
            return new Block(canonical, Optional.empty(), Optional.of(leaves));
        }

        @Override
        public String display() {
            return "(block)";
        }

        /** Two blocks are equal when their canonical forms are. */
        @Override
        public boolean equals(final Object other) {
            return other instanceof Block that && this.canonical.equals(that.canonical);
        }

        @Override
        public int hashCode() {
            return this.canonical.hashCode();
        }
    }

    /** A value Keycloak or the files keep secret: never compared, never written. */
    record Secret() implements ComparableValue {
        @Override
        public String display() {
            return "(a secret)";
        }
    }

    /**
     * A value written with a variable that has no value: not compared.
     *
     * @param variable the name of the variable
     */
    record Unresolved(String variable) implements ComparableValue {
        @Override
        public String display() {
            return "(variable '" + this.variable + "' has no value)";
        }
    }

    private static String yaml(final String value, final boolean inList) {
        if (needsQuotes(value, inList)) {
            return "\""
                    + value.replace("\\", "\\\\")
                            .replace("\"", "\\\"")
                            .replace("\n", "\\n")
                            .replace("\r", "\\r")
                            .replace("\t", "\\t")
                    + "\"";
        }
        return value;
    }

    private static boolean needsQuotes(final String value, final boolean inList) {
        if (value.isEmpty() || !value.equals(value.strip()) || value.contains("\t") || value.contains("\r")) {
            return true;
        }
        if (value.contains(": ") || value.contains(" #") || value.endsWith(":") || value.contains("\n")) {
            return true;
        }
        char first = value.charAt(0);
        if ("[]{}&*!|>'\"%@`#,?".indexOf(first) >= 0) {
            return true;
        }
        if (first == '-' && (value.length() == 1 || value.charAt(1) == ' ')) {
            return true;
        }
        return inList && (value.contains(",") || value.contains("[") || value.contains("]"));
    }
}
