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

import java.util.List;
import java.util.Map;

/**
 * Colours, line by line, a report that is already built: the dry run (shared with the command line, whose text must not
 * change) and the diff (built by the domain, which holds no colour). A line's colour depends only on how it starts, so
 * a name that contains {@code " + "} never changes it.
 */
final class ReportColours {

    private static final String ITEM_INDENT = "  ";
    private static final Map<String, Tone> DIFF_SECTIONS = Map.of(
            "In Keycloak, not in the files:", Tone.ERROR,
            "In the files, not in Keycloak:", Tone.SUCCESS,
            "Different:", Tone.WARNING,
            "Not compared:", Tone.MUTED);

    private ReportColours() {}

    /** The text of a dry run, each line in the colour of its meaning; the same text without colours. */
    static String dryRun(final String text, final ShellStyle style) {
        if (!style.colours()) {
            return text;
        }
        StringBuilder out = new StringBuilder();
        int start = 0;
        while (start < text.length()) {
            int newline = text.indexOf('\n', start);
            int end = newline < 0 ? text.length() : newline;
            int contentEnd = end > start && text.charAt(end - 1) == '\r' ? end - 1 : end;
            String line = text.substring(start, contentEnd);
            out.append(dryRunLine(line, style)).append(text, contentEnd, newline < 0 ? end : end + 1);
            start = newline < 0 ? text.length() : newline + 1;
        }
        return out.toString();
    }

    /** A header line of a command, in bold. */
    static String header(final String text, final ShellStyle style) {
        return style.paint(Tone.TITLE, text);
    }

    /** A line that tells what was left out, in grey. */
    static String skipped(final String text, final ShellStyle style) {
        return style.paint(Tone.MUTED, text);
    }

    /** The answer of an import with nothing to do, in grey. */
    static String nothingToImport(final ShellStyle style) {
        return style.paint(Tone.MUTED, "Nothing to import");
    }

    private static String dryRunLine(final String line, final ShellStyle style) {
        if (line.startsWith("Realm '") || line.startsWith("Dry run:")) {
            return style.paint(Tone.TITLE, line);
        }
        if (line.startsWith("  + ")) {
            return style.paint(Tone.SUCCESS, line);
        }
        if (line.startsWith("  ~ ")) {
            return style.paint(Tone.WARNING, line);
        }
        if (line.startsWith("  - ")) {
            return style.paint(Tone.ERROR, line);
        }
        if (line.startsWith("  (not compared:")) {
            return style.paint(Tone.MUTED, line);
        }
        return line;
    }

    /** The lines of a diff joined, the header in bold, each section and its items in the colour of the section. */
    static String diff(final List<String> lines, final ShellStyle style) {
        StringBuilder out = new StringBuilder();
        Tone section = null;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (i > 0) {
                out.append(System.lineSeparator());
            }
            if (i == 0) {
                out.append(style.paint(Tone.TITLE, line));
            } else if ("No difference".equals(line)) {
                out.append(style.paint(Tone.SUCCESS, style.ok() + " " + line));
            } else if (DIFF_SECTIONS.containsKey(line)) {
                section = DIFF_SECTIONS.get(line);
                out.append(style.paint(section, line));
            } else if (section != null && line.startsWith(ITEM_INDENT)) {
                out.append(style.paint(section, line));
            } else {
                out.append(line);
            }
        }
        return out.toString();
    }
}
