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

package io.github.doriangrelu.keycloak.config.infrastructure.cli.shell;

import io.github.doriangrelu.keycloak.config.domain.definition.WrittenValue;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A value written in a file, as the shell shows it (ADR-015): a text as written, texts separated by commas, a list
 * of objects summed up by its count, or in full as indented blocks.
 */
final class ValueLines {

    private static final String INDENT = "  ";

    private ValueLines() {}

    /**
     * @param value the value, its secrets already masked
     * @param full whether a list of objects is shown in full rather than counted
     * @return one line, or the lines of a list of objects shown in full
     */
    static List<String> of(final WrittenValue value, final boolean full) {
        return switch (value) {
            case WrittenValue.Text text -> List.of(text.raw());
            case WrittenValue.Texts texts -> List.of(texts.raws().isEmpty() ? "[]" : String.join(", ", texts.raws()));
            case WrittenValue.Items items -> items(items.items(), full);
        };
    }

    private static List<String> items(final List<Object> items, final boolean full) {
        if (items.isEmpty()) {
            return List.of("[]");
        }
        if (!full) {
            return List.of(
                    items.size() == 1 ? "1 item (--full to show them)" : items.size() + " items (--full to show them)");
        }
        List<String> lines = new ArrayList<>();
        items.forEach(item -> element(lines, "", item));
        return lines;
    }

    /** An element of a list: {@code - } before its first line, its other lines aligned under it. */
    private static void element(final List<String> lines, final String indent, final Object item) {
        if (item instanceof Map<?, ?> map && !map.isEmpty()) {
            List<String> entries = new ArrayList<>();
            entries(entries, map);
            lines.add(indent + "- " + entries.getFirst());
            entries.subList(1, entries.size()).forEach(line -> lines.add(indent + INDENT + line));
        } else {
            lines.add(indent + "- " + scalar(item));
        }
    }

    /** The entries of an object, from the column 0. */
    private static void entries(final List<String> lines, final Map<?, ?> map) {
        map.forEach((name, value) -> {
            if (value instanceof Map<?, ?> inner && !inner.isEmpty()) {
                lines.add(name + ":");
                List<String> nested = new ArrayList<>();
                entries(nested, inner);
                nested.forEach(line -> lines.add(INDENT + line));
            } else if (value instanceof List<?> list && !list.isEmpty()) {
                lines.add(name + ":");
                list.forEach(item -> element(lines, INDENT, item));
            } else {
                lines.add(name + ": " + scalar(value));
            }
        });
    }

    private static String scalar(final Object value) {
        return switch (value) {
            case null -> "null";
            case Map<?, ?> map -> map.isEmpty() ? "{}" : map.toString();
            // a list in a list, rare in a realm file: on one line
            case List<?> list -> list.isEmpty() ? "[]" : list.toString();
            default -> String.valueOf(value);
        };
    }
}
