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

import io.github.doriangrelu.keycloak.config.domain.definition.DeletionPlan;
import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citation;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citing;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The plan of a deletion (ADR-015): {@code Will be deleted:}, then the element and what goes with it, then the
 * citations removed, the values an object writes under one key joined; the positions are aligned on the longest text.
 * Then the message of a type that stays declared.
 */
final class DeletionLines {

    private static final String INDENT = "  ";
    /** The least space between two columns. */
    private static final String GAP = "  ";

    private DeletionLines() {}

    /** A line: what is removed, painted and plain (for the width), and where it is written. */
    private record Row(String text, String painted, Origin where) {}

    /** The citations of one object under one key. */
    private record Holder(Citing citing, KeyPath key) {}

    static List<String> of(final ShellStyle style, final DeletionPlan plan) {
        List<Row> rows = new ArrayList<>();
        plan.deleted().forEach(deleted -> rows.add(new Row(deleted.label(), deleted.label(), deleted.origin())));
        Map<Holder, Set<String>> values = new LinkedHashMap<>();
        for (Citation citation : plan.citations()) {
            values.computeIfAbsent(new Holder(citation.citing(), citation.key()), holder -> new LinkedHashSet<>())
                    .add(citation.written());
        }
        values.forEach((holder, written) -> rows.add(citation(style, holder, written)));
        int width = rows.stream().mapToInt(row -> row.text().length()).max().orElse(0);
        List<String> lines = new ArrayList<>();
        lines.add(style.paint(Tone.TITLE, "Will be deleted:"));
        rows.forEach(row -> lines.add(INDENT
                + row.painted()
                + " ".repeat(width - row.text().length())
                + GAP
                + style.paint(Tone.MUTED, where(row.where()))));
        plan.keptDeclaration().ifPresent(lines::add);
        return lines;
    }

    /**
     * {@code <name>  <key>: <values>}; the values are left out when they are only the last segment of the key, such as
     * {@code clientScopeMappings."shop-web"}.
     */
    private static Row citation(final ShellStyle style, final Holder holder, final Set<String> written) {
        String key = DetailLines.key(holder.key());
        if (!(written.size() == 1 && written.contains(holder.key().segments().getLast()))) {
            key += ": " + String.join(", ", written);
        }
        String name = holder.citing().name();
        return new Row(
                name + GAP + key,
                style.paint(Tone.NAME, name) + GAP + key,
                holder.citing().origin());
    }

    /** {@code <file>:<line>}, or the file alone for its root (line 0). */
    private static String where(final Origin origin) {
        return origin.line() == 0 ? origin.file() : origin.file() + ":" + origin.line();
    }
}
