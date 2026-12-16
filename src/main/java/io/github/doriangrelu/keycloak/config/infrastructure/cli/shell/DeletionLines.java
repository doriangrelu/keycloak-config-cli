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
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Removal;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The plan of a deletion (ADR-015): {@code Will be deleted:}, then the element and what goes with it, then the
 * citations removed, the values an object writes under one key joined; the positions are aligned on the longest text.
 * Then the message of a type that stays declared. A refused deletion lists the citations to handle by hand the same
 * way.
 */
final class DeletionLines {

    private static final String INDENT = "  ";
    /** The least space between two columns. */
    private static final String GAP = "  ";

    private DeletionLines() {}

    /** A line: its text, painted and plain (for the width), where it is written, then what follows the position. */
    private record Row(String text, String painted, Origin where, String suffix) {}

    /** The citations of one object under one key. */
    private record Holder(Citing citing, KeyPath key) {}

    /** The values an object writes under a key, and whether the whole key is removed. */
    private static final class Values {
        private final Set<String> written = new LinkedHashSet<>();
        private boolean wholeKey;
    }

    static List<String> of(final ShellStyle style, final DeletionPlan plan) {
        List<Row> rows = new ArrayList<>();
        plan.deleted().forEach(deleted -> rows.add(new Row(deleted.label(), deleted.label(), deleted.origin(), "")));
        rows.addAll(citations(style, plan.citations(), ""));
        List<String> lines = new ArrayList<>();
        lines.add(style.paint(Tone.TITLE, "Will be deleted:"));
        lines.addAll(aligned(style, rows));
        plan.keptDeclaration().ifPresent(kept -> lines.add(style.paint(Tone.WARNING, style.warn() + " " + kept)));
        return lines;
    }

    /**
     * A refused deletion: the citations that cannot be removed, those whose placeholder may cite the element, then the
     * free texts that mention it.
     */
    static List<String> refused(final ShellStyle style, final DeletionPlan plan) {
        List<Row> rows = new ArrayList<>(citations(style, plan.manual(), ""));
        rows.addAll(citations(style, plan.uncertain(), style.paint(Tone.WARNING, " (placeholder: may cite it)")));
        plan.mentions().forEach(mention -> {
            String text = DetailLines.key(mention.key()) + GAP + "mentions it";
            rows.add(row(style, mention.citing(), text));
        });
        List<String> lines = new ArrayList<>();
        lines.add(plan.element().label() + " cannot be deleted: handle these citations by hand first");
        lines.addAll(aligned(style, rows));
        return lines;
    }

    private static List<String> aligned(final ShellStyle style, final List<Row> rows) {
        int width = rows.stream().mapToInt(row -> row.text().length()).max().orElse(0);
        return rows.stream()
                .map(row -> INDENT
                        + row.painted()
                        + " ".repeat(width - row.text().length())
                        + GAP
                        + style.paint(Tone.MUTED, where(row.where()))
                        + row.suffix())
                .toList();
    }

    /**
     * {@code <name>  <key>: <values>}, one line per object and key; a key removed whole is shown alone, such as
     * {@code clientScopeMappings."shop-web"}.
     */
    private static List<Row> citations(final ShellStyle style, final List<Citation> citations, final String suffix) {
        Map<Holder, Values> holders = new LinkedHashMap<>();
        for (Citation citation : citations) {
            Values values =
                    holders.computeIfAbsent(new Holder(citation.citing(), citation.key()), holder -> new Values());
            values.written.add(citation.written());
            values.wholeKey |= wholeKey(citation);
        }
        List<Row> rows = new ArrayList<>();
        holders.forEach((holder, values) -> {
            String key = DetailLines.key(holder.key());
            if (!values.wholeKey) {
                key += ": " + String.join(", ", values.written);
            }
            Row row = row(style, holder.citing(), key);
            rows.add(new Row(row.text(), row.painted(), row.where(), suffix));
        });
        return rows;
    }

    /** Whether the citation goes with its whole key, rather than one of its values or its object. */
    private static boolean wholeKey(final Citation citation) {
        Optional<Removal> removal = citation.removal();
        return removal.isPresent()
                && removal.get() instanceof Removal.Key key
                && key.key().equals(citation.key());
    }

    private static Row row(final ShellStyle style, final Citing citing, final String text) {
        String name = citing.name();
        return new Row(name + GAP + text, style.paint(Tone.NAME, name) + GAP + text, citing.origin(), "");
    }

    /** {@code <file>:<line>}, or the file alone for its root (line 0). */
    private static String where(final Origin origin) {
        return origin.line() == 0 ? origin.file() : origin.file() + ":" + origin.line();
    }
}
