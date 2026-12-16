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

import io.github.doriangrelu.keycloak.config.application.definition.ElementDetail;
import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.WrittenValue;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citation;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citing;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Mention;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Finding;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * The detail of a client, a role or a group (ADR-015): the identifier and its positions, the fields, {@code Other
 * keys:}, {@code Used by:}, {@code Rule findings:}; an empty section is left out. The columns of a section are aligned
 * on its longest text.
 */
final class DetailLines {

    private static final String INDENT = "  ";
    /** The least space between two columns. */
    private static final String GAP = "  ";

    private static final Pattern WORD = Pattern.compile("[A-Za-z0-9_]+");

    private DetailLines() {}

    /** A label and its value, as a section of values shows them. */
    private record Labelled(String label, WrittenValue value) {}

    /** A line of {@code Used by:}: who cites, through which key, where; the plain texts give the widths. */
    private record UsedBy(String who, String paintedWho, String key, String where) {}

    /**
     * @param full whether the lists of objects are shown in full rather than counted
     */
    static List<String> of(final ShellStyle style, final ElementDetail detail, final boolean full) {
        List<String> lines = new ArrayList<>();
        lines.add(style.paint(Tone.NAME, detail.element().id())
                + style.paint(
                        Tone.MUTED,
                        GAP + detail.origins().stream().map(DetailLines::where).collect(Collectors.joining(", "))));
        values(
                lines,
                detail.fields().stream()
                        .map(shown -> new Labelled(shown.label(), shown.value()))
                        .toList(),
                full);
        if (!detail.otherKeys().isEmpty()) {
            lines.add(style.paint(Tone.TITLE, "Other keys:"));
            values(
                    lines,
                    detail.otherKeys().stream()
                            .map(other -> new Labelled(key(other.key()), other.value()))
                            .toList(),
                    full);
        }
        usedBy(lines, style, detail);
        findings(lines, style, detail);
        return lines;
    }

    /**
     * {@code   <label>  <value>}, the labels padded to the longest one; a value on several lines puts its label alone,
     * then its lines indented.
     */
    private static void values(final List<String> lines, final List<Labelled> values, final boolean full) {
        int width =
                values.stream().mapToInt(value -> value.label().length()).max().orElse(0);
        for (Labelled labelled : values) {
            List<String> value = ValueLines.of(labelled.value(), full);
            if (value.size() == 1) {
                lines.add(INDENT + padded(labelled.label(), width) + GAP + value.getFirst());
            } else {
                lines.add(INDENT + labelled.label());
                value.forEach(line -> lines.add(INDENT + INDENT + line));
            }
        }
    }

    /**
     * {@code   <kind> <name>  <key>: <written>  <file>:<line>}, the first two columns padded to their longest text;
     * then the citations through a placeholder, then the mentions.
     */
    private static void usedBy(final List<String> lines, final ShellStyle style, final ElementDetail detail) {
        List<UsedBy> rows = new ArrayList<>();
        detail.usedBy().forEach(citation -> rows.add(citation(style, citation, "")));
        detail.possiblyUsedBy()
                .forEach(citation ->
                        rows.add(citation(style, citation, style.paint(Tone.WARNING, " (placeholder: may cite it)"))));
        detail.mentions().forEach(mention -> rows.add(mention(style, mention)));
        if (rows.isEmpty()) {
            return;
        }
        int whoWidth = rows.stream().mapToInt(row -> row.who().length()).max().orElse(0);
        int keyWidth = rows.stream().mapToInt(row -> row.key().length()).max().orElse(0);
        lines.add(style.paint(Tone.TITLE, "Used by:"));
        rows.forEach(row -> lines.add(INDENT
                + row.paintedWho()
                + " ".repeat(whoWidth - row.who().length())
                + GAP
                + padded(row.key(), keyWidth)
                + GAP
                + row.where()));
    }

    /** The written text is left out when it is the last segment of the key, such as {@code clientScopeMappings."shop"}. */
    private static UsedBy citation(final ShellStyle style, final Citation citation, final String suffix) {
        String key = key(citation.key());
        if (!citation.written().equals(citation.key().segments().getLast())) {
            key += ": " + citation.written();
        }
        return usedBy(style, citation.citing(), key, suffix);
    }

    private static UsedBy mention(final ShellStyle style, final Mention mention) {
        return usedBy(style, mention.citing(), key(mention.key()) + GAP + "mentions it", "");
    }

    private static UsedBy usedBy(final ShellStyle style, final Citing citing, final String key, final String suffix) {
        String kind = citing.kind().label() + " ";
        return new UsedBy(
                kind + citing.name(),
                kind + style.paint(Tone.NAME, citing.name()),
                key,
                style.paint(Tone.MUTED, where(citing.origin())) + suffix);
    }

    /**
     * A key as the shell shows it: each segment that is not a plain word quoted, a double quote inside escaped, such as
     * {@code attributes."pkce.code.challenge.method"} or {@code clientRoles."shop-web"}.
     */
    static String key(final KeyPath key) {
        return key.segments().stream()
                .map(segment -> WORD.matcher(segment).matches()
                        ? segment
                        : "\"" + segment.replace("\\", "\\\\").replace("\"", "\\\"") + "\"")
                .collect(Collectors.joining("."));
    }

    private static String padded(final String text, final int width) {
        return text + " ".repeat(width - text.length());
    }

    private static void findings(final List<String> lines, final ShellStyle style, final ElementDetail detail) {
        if (detail.findings().isEmpty() && detail.unverifiable().isEmpty()) {
            return;
        }
        lines.add(style.paint(Tone.TITLE, "Rule findings:"));
        detail.findings().forEach(finding -> lines.add(FindingLines.finding(style, finding, Optional.empty())));
        if (!detail.unverifiable().isEmpty()) {
            lines.add(unchecked(style, detail.unverifiable()));
        }
    }

    /** The "Not checked" line under the rule findings, shared by every show. */
    static String unchecked(final ShellStyle style, final List<Finding> unverifiable) {
        return INDENT
                + style.paint(
                        Tone.MUTED,
                        "  Not checked (placeholders): "
                                + unverifiable.stream()
                                        .map(Finding::ruleId)
                                        .distinct()
                                        .collect(Collectors.joining(", ")));
    }

    /** {@code <file>:<line>}, or the file alone for its root (line 0). */
    private static String where(final Origin origin) {
        return origin.line() == 0 ? origin.file() : origin.file() + ":" + origin.line();
    }
}
