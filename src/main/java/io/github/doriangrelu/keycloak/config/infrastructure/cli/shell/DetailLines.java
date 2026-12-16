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
 * keys:}, {@code Used by:}, {@code Rule findings:}; an empty section is left out.
 */
final class DetailLines {

    private static final String SEPARATOR = "  ";
    private static final Pattern WORD = Pattern.compile("[A-Za-z0-9_]+");

    private DetailLines() {}

    /**
     * @param full whether the lists of objects are shown in full rather than counted
     */
    static List<String> of(final ShellStyle style, final ElementDetail detail, final boolean full) {
        List<String> lines = new ArrayList<>();
        lines.add(style.paint(Tone.NAME, detail.element().id())
                + style.paint(
                        Tone.MUTED,
                        SEPARATOR
                                + detail.origins().stream()
                                        .map(DetailLines::where)
                                        .collect(Collectors.joining(", "))));
        detail.fields().forEach(shown -> shown(lines, shown, full));
        if (!detail.otherKeys().isEmpty()) {
            lines.add(style.paint(Tone.TITLE, "Other keys:"));
            detail.otherKeys().forEach(shown -> shown(lines, shown, full));
        }
        usedBy(lines, style, detail);
        findings(lines, style, detail);
        return lines;
    }

    /** {@code   <label>  <value>}, or the label then the lines of the value, indented, when they are several. */
    private static void shown(final List<String> lines, final ElementDetail.Shown shown, final boolean full) {
        List<String> value = ValueLines.of(shown.value(), full);
        if (value.size() == 1) {
            lines.add(SEPARATOR + shown.label() + SEPARATOR + value.getFirst());
        } else {
            lines.add(SEPARATOR + shown.label());
            value.forEach(line -> lines.add(SEPARATOR + SEPARATOR + line));
        }
    }

    private static void usedBy(final List<String> lines, final ShellStyle style, final ElementDetail detail) {
        List<String> section = new ArrayList<>();
        detail.usedBy().forEach(citation -> section.add(citation(style, citation, "")));
        detail.possiblyUsedBy()
                .forEach(citation -> section.add(
                        citation(style, citation, style.paint(Tone.WARNING, " (placeholder: may cite it)"))));
        detail.mentions().forEach(mention -> section.add(mention(style, mention)));
        if (!section.isEmpty()) {
            lines.add(style.paint(Tone.TITLE, "Used by:"));
            lines.addAll(section);
        }
    }

    /**
     * {@code   <kind> <name>  <key>: <written>  <file>:<line>}; the written text is left out when it is the last segment
     * of the key, such as {@code clientScopeMappings."shop"}.
     */
    private static String citation(final ShellStyle style, final Citation citation, final String suffix) {
        String key = key(citation.key());
        if (!citation.written().equals(citation.key().segments().getLast())) {
            key += ": " + citation.written();
        }
        return citing(style, citation.citing())
                + SEPARATOR
                + key
                + SEPARATOR
                + style.paint(Tone.MUTED, where(citation.citing().origin()))
                + suffix;
    }

    /**
     * The key, each segment that is not a plain word quoted: {@code clientRoles."shop-web"}, the id of a client being
     * often written with hyphens or placeholders.
     */
    private static String key(final KeyPath key) {
        return key.segments().stream()
                .map(segment -> WORD.matcher(segment).matches() ? segment : "\"" + segment + "\"")
                .collect(Collectors.joining("."));
    }

    private static String mention(final ShellStyle style, final Mention mention) {
        return citing(style, mention.citing()) + SEPARATOR + key(mention.key()) + SEPARATOR + "mentions it" + SEPARATOR
                + style.paint(Tone.MUTED, where(mention.citing().origin()));
    }

    private static String citing(final ShellStyle style, final Citing citing) {
        return SEPARATOR + citing.kind().label() + " " + style.paint(Tone.NAME, citing.name());
    }

    private static void findings(final List<String> lines, final ShellStyle style, final ElementDetail detail) {
        if (detail.findings().isEmpty() && detail.unverifiable().isEmpty()) {
            return;
        }
        lines.add(style.paint(Tone.TITLE, "Rule findings:"));
        detail.findings().forEach(finding -> lines.add(FindingLines.finding(style, finding, Optional.empty())));
        if (!detail.unverifiable().isEmpty()) {
            lines.add(SEPARATOR
                    + style.paint(
                            Tone.MUTED,
                            "Not checked (placeholders): "
                                    + detail.unverifiable().stream()
                                            .map(Finding::ruleId)
                                            .distinct()
                                            .collect(Collectors.joining(", "))));
        }
    }

    /** {@code <file>:<line>}, or the file alone for its root (line 0). */
    private static String where(final Origin origin) {
        return origin.line() == 0 ? origin.file() : origin.file() + ":" + origin.line();
    }
}
