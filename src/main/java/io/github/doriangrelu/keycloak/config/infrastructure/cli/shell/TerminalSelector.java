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
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.jline.keymap.BindingReader;
import org.jline.keymap.KeyMap;
import org.jline.terminal.Attributes;
import org.jline.terminal.Size;
import org.jline.terminal.Terminal;
import org.jline.utils.AttributedString;
import org.jline.utils.AttributedStringBuilder;
import org.jline.utils.Display;
import org.jline.utils.InfoCmp.Capability;

/**
 * Chooses in a list with the arrow keys on a JLine terminal (US-011-02): one answer with Enter, several with Space
 * and Enter. A list of more than {@value #WINDOW} options shows {@value #WINDOW} lines at a time and is filtered by
 * typing. Ctrl+C, Ctrl+D, Escape twice or the end of the input abandon the command: the list reads Ctrl+C as a key,
 * not as a signal, and gives the terminal back as it was, without colour. The list is drawn with JLine styles, so that
 * the width of a label is that of its visible text.
 */
final class TerminalSelector {

    private static final int WINDOW = 8;

    private static final String RESET = "\u001b[0m";

    private final Terminal terminal;
    private final ShellStyle style;

    /** Without colours. */
    TerminalSelector(Terminal terminal) {
        this(terminal, ShellStyle.plain());
    }

    TerminalSelector(Terminal terminal, ShellStyle style) {
        this.terminal = terminal;
        this.style = Objects.requireNonNull(style, "style");
    }

    /** Returns the index of the chosen option; a {@code start} outside the list means the first option. */
    int selectOne(String question, List<SelectorOption> options, int start) {
        int first = start >= 0 && start < options.size() ? start : 0;
        return run(question, options, Set.of(first), false).iterator().next();
    }

    /** Returns the indices of the checked options, in the order of the list. */
    Set<Integer> selectMany(String question, List<SelectorOption> options, Set<Integer> checked) {
        return run(question, options, checked, true);
    }

    private Set<Integer> run(String question, List<SelectorOption> options, Set<Integer> initial, boolean many) {
        if (options.isEmpty()) {
            throw new IllegalArgumentException("A list to choose from needs at least one option");
        }
        boolean filterable = options.size() > WINDOW;
        int labelWidth =
                options.stream().mapToInt(o -> o.label().length()).max().orElse(0);
        Set<Integer> checked = new TreeSet<>();
        for (int index : initial) {
            if (index >= 0 && index < options.size()) {
                checked.add(index);
            }
        }
        // index, in the full list, of the highlighted option
        int at = many || checked.isEmpty() ? 0 : checked.iterator().next();
        StringBuilder filter = new StringBuilder();

        Attributes saved = terminal.getAttributes();
        try {
            terminal.enterRawMode();
            // raw mode keeps the signals: Ctrl+C would stop the shell instead of reaching the list, which cancels
            Attributes keysOnly = new Attributes(terminal.getAttributes());
            keysOnly.setLocalFlag(Attributes.LocalFlag.ISIG, false);
            terminal.setAttributes(keysOnly);
            terminal.puts(Capability.cursor_invisible);
            Display display = new Display(terminal, false);
            Size size = terminal.getSize();
            display.resize(size.getRows() > 0 ? size.getRows() : 24, size.getColumns() > 0 ? size.getColumns() : 80);
            BindingReader reader = new BindingReader(terminal.reader());
            KeyMap<String> keys = keys();
            while (true) {
                List<Integer> shown = shown(options, filter.toString());
                int position = shown.indexOf(at);
                if (position < 0) {
                    position = 0;
                    at = shown.isEmpty() ? -1 : shown.get(0);
                }
                display.update(
                        view(question, options, shown, position, checked, many, filterable, filter, labelWidth), -1);
                String operation = reader.readBinding(keys);
                if ("char".equals(operation) && ShellTerminal.WINDOWS_BACKSPACE.equals(reader.getLastBinding())) {
                    // a key map binds only ASCII keys: the Backspace of a Windows console comes as a character
                    operation = "backspace";
                }
                if (operation == null || operation.equals("cancel")) {
                    throw new CommandCancelledException();
                }
                switch (operation) {
                    case "up" -> at = shown.isEmpty() ? at : shown.get((position + shown.size() - 1) % shown.size());
                    case "down" -> at = shown.isEmpty() ? at : shown.get((position + 1) % shown.size());
                    case "space" -> {
                        if (many && at >= 0 && !checked.remove(at)) {
                            checked.add(at);
                        }
                    }
                    case "backspace" -> {
                        if (filterable && !filter.isEmpty()) {
                            filter.setLength(filter.length() - 1);
                            at = -1;
                        }
                    }
                    case "char" -> {
                        if (filterable) {
                            filter.append(reader.getLastBinding());
                            at = -1;
                        }
                    }
                    case "enter" -> {
                        if (at >= 0) {
                            Set<Integer> answer = many ? new TreeSet<>(checked) : Set.of(at);
                            // the list is erased, then the answer is written as plain text where the question was
                            display.update(List.of(), 0);
                            terminal.writer().print(summary(question, options, answer, many));
                            return answer;
                        }
                    }
                    default -> {}
                }
            }
        } finally {
            terminal.puts(Capability.cursor_visible);
            terminal.setAttributes(saved);
            if (this.style.colours()) {
                // whatever stopped the list, the next line is written without its colours
                terminal.writer().print(RESET);
            }
            terminal.writer().println();
            terminal.flush();
        }
    }

    private static List<Integer> shown(List<SelectorOption> options, String filter) {
        String wanted = filter.toLowerCase(Locale.ROOT);
        List<Integer> shown = new ArrayList<>();
        for (int i = 0; i < options.size(); i++) {
            if (options.get(i).label().toLowerCase(Locale.ROOT).contains(wanted)) {
                shown.add(i);
            }
        }
        return shown;
    }

    /**
     * The lines of the list: the question in bold, the highlighted option in bold cyan, {@code [x]} in green, the
     * explanations and the help in grey. The labels are padded on their own length, the styles taking no column.
     */
    private List<AttributedString> view(
            String question,
            List<SelectorOption> options,
            List<Integer> shown,
            int position,
            Set<Integer> checked,
            boolean many,
            boolean filterable,
            CharSequence filter,
            int labelWidth) {
        List<AttributedString> lines = new ArrayList<>();
        lines.add(new AttributedStringBuilder()
                .styled(this.style.attributes(Tone.TITLE), "? " + question)
                .append(filter.isEmpty() ? "" : "  filter: " + filter)
                .toAttributedString());
        int from = Math.max(0, Math.min(position - WINDOW / 2, shown.size() - WINDOW));
        for (int k = from; k < Math.min(shown.size(), from + WINDOW); k++) {
            int index = shown.get(k);
            SelectorOption option = options.get(index);
            boolean current = k == position;
            AttributedStringBuilder line = new AttributedStringBuilder().append("  ");
            if (current) {
                line.styled(this.style.attributes(Tone.NAME), this.style.pointer() + " ");
            } else {
                line.append(" ".repeat(this.style.pointer().length() + 1));
            }
            if (many) {
                if (checked.contains(index)) {
                    line.styled(this.style.attributes(Tone.SUCCESS), "[x]").append(" ");
                } else {
                    line.append("[ ] ");
                }
            }
            if (current) {
                line.styled(this.style.attributes(Tone.NAME), option.label());
            } else {
                line.append(option.label());
            }
            line.append(" ".repeat(Math.max(0, labelWidth - option.label().length())))
                    .append("  ")
                    .styled(this.style.attributes(Tone.MUTED), option.explanation());
            lines.add(line.toAttributedString());
        }
        if (shown.isEmpty()) {
            lines.add(new AttributedString("    (no match)"));
        }
        String help = many ? "↑↓ move · Space check · Enter confirm" : "↑↓ choose · Enter confirm";
        lines.add(new AttributedStringBuilder()
                .append("  ")
                .styled(this.style.attributes(Tone.MUTED), filterable ? help + " · type to filter" : help)
                .toAttributedString());
        return lines;
    }

    /** The answer where the question was: {@code ? <question>: <labels>}, the labels in bold cyan. */
    private String summary(String question, List<SelectorOption> options, Set<Integer> answer, boolean many) {
        AttributedStringBuilder summary =
                new AttributedStringBuilder().styled(this.style.attributes(Tone.TITLE), "? " + question + ":");
        summary.append(" ");
        if (many && answer.isEmpty()) {
            summary.append("none");
        } else {
            summary.styled(
                    this.style.attributes(Tone.NAME),
                    answer.stream().map(i -> options.get(i).label()).collect(Collectors.joining(", ")));
        }
        return summary.toAttributedString().toAnsi(this.terminal);
    }

    private KeyMap<String> keys() {
        KeyMap<String> keys = new KeyMap<>();
        keys.bind("up", KeyMap.key(terminal, Capability.key_up), "\033[A", "\033OA");
        keys.bind("down", KeyMap.key(terminal, Capability.key_down), "\033[B", "\033OB");
        keys.bind("enter", "\r", "\n");
        keys.bind("space", " ");
        keys.bind("backspace", "\177", "\b");
        keys.bind("cancel", KeyMap.ctrl('C'), KeyMap.ctrl('D'), "\033\033");
        for (char c = '!'; c <= '~'; c++) {
            keys.bind("char", String.valueOf(c));
        }
        keys.setUnicode("char");
        return keys;
    }
}
