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

import io.github.doriangrelu.keycloak.config.application.definition.ByHand;
import io.github.doriangrelu.keycloak.config.application.definition.FixResult;
import io.github.doriangrelu.keycloak.config.application.definition.PlannedFix;
import io.github.doriangrelu.keycloak.config.application.definition.ShownValues;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyChange;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyValue;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Severity;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The lines of {@code rules fix} (ADR-015): a fix {@code <identifier>  <key>: <before> -> <after>  (<rule>)}, the
 * identifiers aligned, then {@code  type: <before> -> <after>} when the fix changes the application type of a client
 * and {@code  in <file>, <file>} when it writes more than one file, or when another line of the same identifier writes
 * other files (the different fixes of two copies); the findings to fix by hand; the result. A secret
 * written as it is never shows: {@link ShownValues}.
 */
final class FixLines {

    private static final String ABSENT = "(absent)";
    private static final String REMOVED = "(removed)";
    private static final Set<String> BOOLEANS = Set.of("true", "false");

    private FixLines() {}

    /** {@code Fixes:}, then a line per fix. */
    static List<String> plan(final ShellStyle style, final List<PlannedFix> fixes) {
        List<String> lines = new ArrayList<>();
        lines.add(style.paint(Tone.TITLE, "Fixes:"));
        int width = width(fixes.stream().map(PlannedFix::identifier).toList());
        Set<String> inFiles = identifiersInDifferentFiles(fixes);
        fixes.forEach(fix -> lines.add("  " + line(style, fix, width, inFiles)));
        return lines;
    }

    /** The lines of the fixes without colours, as the choices of the list to check show them. */
    static List<String> labels(final List<PlannedFix> fixes) {
        int width = width(fixes.stream().map(PlannedFix::identifier).toList());
        Set<String> inFiles = identifiersInDifferentFiles(fixes);
        return fixes.stream()
                .map(fix -> line(ShellStyle.plain(), fix, width, inFiles))
                .toList();
    }

    /** {@code To fix by hand:}, then {@code   <identifier>  [<severity>] <rule>: <message>}; nothing when none. */
    static List<String> byHand(final ShellStyle style, final List<ByHand> findings) {
        if (findings.isEmpty()) {
            return List.of();
        }
        List<String> lines = new ArrayList<>();
        lines.add(style.paint(Tone.TITLE, "To fix by hand:"));
        int width = width(findings.stream().map(ByHand::identifier).toList());
        for (ByHand finding : findings) {
            Tone tone = finding.finding().severity() == Severity.REQUIRED ? Tone.ERROR : Tone.WARNING;
            lines.add("  " + style.paint(Tone.NAME, pad(finding.identifier(), width)) + "  "
                    + style.paint(
                            tone,
                            "[%s] %s: %s"
                                    .formatted(
                                            finding.finding().severity().name().toLowerCase(Locale.ROOT),
                                            finding.finding().ruleId(),
                                            finding.finding().message())));
        }
        return lines;
    }

    /** {@code <ok> <n> fixes written to <files>}, then what the rules still say. */
    static List<String> result(final ShellStyle style, final FixResult result) {
        String fixes = result.written() == 1 ? "1 fix" : result.written() + " fixes";
        String remaining = result.remaining() == 0
                ? "  Nothing left to fix"
                : "  Still to fix: " + result.remaining() + " (rules check for the details)";
        return List.of(
                style.paint(
                        Tone.SUCCESS, style.ok() + " " + fixes + " written to " + String.join(", ", result.files())),
                style.paint(Tone.MUTED, remaining));
    }

    /** The identifiers of lines that write different files, such as the different fixes of two copies. */
    private static Set<String> identifiersInDifferentFiles(final List<PlannedFix> fixes) {
        return fixes.stream()
                .collect(Collectors.groupingBy(
                        PlannedFix::identifier, Collectors.mapping(PlannedFix::files, Collectors.toSet())))
                .entrySet()
                .stream()
                .filter(entry -> entry.getValue().size() > 1)
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
    }

    private static String line(
            final ShellStyle style, final PlannedFix fix, final int width, final Set<String> inFiles) {
        String changes = fix.changes().stream().map(FixLines::change).collect(Collectors.joining(", "));
        StringBuilder after = new StringBuilder("  (" + fix.ruleId() + ")");
        fix.typeChange()
                .ifPresent(type -> after.append("  type: ")
                        .append(type.before().optionName())
                        .append(" -> ")
                        .append(type.after().optionName()));
        if (fix.files().size() > 1 || inFiles.contains(fix.identifier())) {
            after.append("  in ").append(String.join(", ", fix.files()));
        }
        return style.paint(Tone.NAME, pad(fix.identifier(), width)) + "  " + changes
                + style.paint(Tone.MUTED, after.toString());
    }

    private static String change(final KeyChange change) {
        return change.key() + ": " + value(change.key(), change.before(), ABSENT) + " -> "
                + value(change.key(), change.after(), REMOVED);
    }

    private static String value(final KeyPath key, final Optional<KeyValue> value, final String none) {
        return value.map(written -> shown(key, written)).orElse(none);
    }

    /** A value as {@code show} would show it: a secret written as it is hidden, a boolean always readable. */
    private static String shown(final KeyPath key, final KeyValue value) {
        return switch (value) {
            case KeyValue.Scalar scalar -> text(key, scalar.value());
            case KeyValue.Listed listed ->
                listed.values().stream().map(text -> text(key, text)).collect(Collectors.joining(", ", "[", "]"));
            case KeyValue.Shapeless shapeless -> "(object)";
        };
    }

    private static String text(final KeyPath key, final TemplatedValue value) {
        String raw = value.raw();
        return BOOLEANS.contains(raw) ? raw : ShownValues.shownText(key, raw);
    }

    private static int width(final List<String> identifiers) {
        return identifiers.stream().mapToInt(String::length).max().orElse(0);
    }

    private static String pad(final String identifier, final int width) {
        return identifier + " ".repeat(width - identifier.length());
    }
}
