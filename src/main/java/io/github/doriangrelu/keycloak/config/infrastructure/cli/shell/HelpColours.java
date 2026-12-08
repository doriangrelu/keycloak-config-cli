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

import java.util.ArrayList;
import java.util.List;

/**
 * The colours of the help of Spring Shell, in a coloured session (US-011-03): its text is kept, its titles are in bold,
 * the names of the commands and of their options stand out. Without colours the text is returned as Spring Shell
 * writes it.
 */
final class HelpColours {

    private static final String INDENT = "\t";
    private static final String LIST_TITLE = "AVAILABLE COMMANDS";

    /** Any line break: Spring Shell ends the lines of the list with the one of the system, of a command with LF. */
    private static final String LINE_BREAK = "\\R";

    private HelpColours() {}

    /** Whether the text is the list of the commands that Spring Shell writes, for {@code help} or an unknown command. */
    static boolean isCommandList(final String text) {
        return text != null && text.startsWith(LIST_TITLE);
    }

    /**
     * The list of the commands: its title and groups in bold, each group after a blank line, the names of the commands
     * (aliases included) in bold cyan before their description.
     */
    static String commands(final String text, final ShellStyle style) {
        if (!style.colours()) {
            return text;
        }
        List<String> shown = new ArrayList<>();
        for (String line : text.split(LINE_BREAK, -1)) {
            if (line.startsWith(INDENT)) {
                shown.add(named(line, ": ", style));
            } else if (line.isBlank()) {
                shown.add(line);
            } else {
                boolean group = !line.equals(LIST_TITLE);
                if (group && !shown.isEmpty() && !shown.getLast().isBlank()) {
                    shown.add("");
                }
                shown.add(style.paint(Tone.TITLE, line));
            }
        }
        return String.join(System.lineSeparator(), shown);
    }

    /**
     * The help of a command: its sections in bold, its name and the names of its options in bold cyan, the types and
     * the optional marks in grey, the mandatory mark in yellow.
     */
    static String command(final String text, final ShellStyle style) {
        if (!style.colours()) {
            return text;
        }
        List<String> shown = new ArrayList<>();
        String section = "";
        for (String line : text.split(LINE_BREAK, -1)) {
            if (line.isBlank()) {
                shown.add(line);
            } else if (!line.startsWith(INDENT)) {
                section = line;
                shown.add(style.paint(Tone.TITLE, line));
            } else {
                shown.add(INDENT + detail(section, line.substring(INDENT.length()), style));
            }
        }
        return String.join(System.lineSeparator(), shown);
    }

    private static String detail(final String section, final String line, final ShellStyle style) {
        // only the options and arguments have names and marks: a description is written as it is
        boolean parameters = section.equals("OPTIONS") || section.startsWith("ARGUMENTS");
        if (parameters && line.startsWith("[Mandatory")) {
            return style.paint(Tone.WARNING, line);
        }
        if (parameters && line.startsWith("[")) {
            return style.paint(Tone.MUTED, line);
        }
        if (parameters && line.startsWith("-")) {
            return option(line, style);
        }
        if (section.equals("NAME")) {
            return named(INDENT + line, " - ", style).substring(INDENT.length());
        }
        return line;
    }

    /** {@code --var String} or {@code --help or -h}: the names in bold cyan, the type in grey. */
    private static String option(final String line, final ShellStyle style) {
        List<String> words = new ArrayList<>();
        for (String word : line.split(" ")) {
            if (word.startsWith("-")) {
                words.add(style.paint(Tone.NAME, word));
            } else if (word.equals("or")) {
                words.add(word);
            } else {
                words.add(style.paint(Tone.MUTED, word));
            }
        }
        return String.join(" ", words);
    }

    /** An indented line whose name ends at the separator: the name in bold cyan, the rest as is. */
    private static String named(final String line, final String separator, final ShellStyle style) {
        String content = line.substring(INDENT.length());
        int end = content.indexOf(separator);
        if (end <= 0) {
            return line;
        }
        return INDENT + style.paint(Tone.NAME, content.substring(0, end)) + content.substring(end);
    }
}
