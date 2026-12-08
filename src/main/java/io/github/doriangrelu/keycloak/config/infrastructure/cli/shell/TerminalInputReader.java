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
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import org.jline.reader.EndOfFileException;
import org.jline.reader.LineReader;
import org.jline.reader.LineReaderBuilder;
import org.jline.reader.UserInterruptException;
import org.jline.terminal.Terminal;

/**
 * Answers the questions of a command on a JLine terminal (US-011-02): a line with JLine's line editing, a secret
 * without echo, a choice with the arrow keys. Nothing typed is kept in a history. Ctrl+C and Ctrl+D abandon the command.
 */
final class TerminalInputReader implements SelectingReader {

    /** Masks every character of a secret: nothing is echoed, not even a star. */
    private static final char NO_ECHO = '\0';

    private final Terminal terminal;
    private final Supplier<ShellStyle> style;
    private final TerminalOutput output;
    private final LineReader lineReader;

    /** Without colours. */
    TerminalInputReader(Terminal terminal) {
        this(terminal, ShellStyle::plain, new TerminalOutput(terminal));
    }

    /**
     * @param style the style of the session, read at each list: it is chosen once the session has started
     * @param output what the session writes on the terminal, told when an answer ends a line: in an airy style, what
     *     is written after an answer (the next question, the result) follows a blank line
     */
    TerminalInputReader(Terminal terminal, Supplier<ShellStyle> style, TerminalOutput output) {
        this.terminal = Objects.requireNonNull(terminal, "terminal");
        this.style = Objects.requireNonNull(style, "style");
        this.output = Objects.requireNonNull(output, "output");
        this.lineReader = ShellTerminal.erasingWithWindowsBackspace(LineReaderBuilder.builder()
                .terminal(terminal)
                .variable(LineReader.DISABLE_HISTORY, true)
                // an answer is taken as typed: no backslash removed, no "!" read as a history event
                .option(LineReader.Option.DISABLE_EVENT_EXPANSION, true)
                .build());
    }

    /** The line typed after the prompt, which the line reader writes, once. */
    @Override
    public String readInput(String prompt) {
        return read(prompt, null);
    }

    /** The secret typed after the prompt, never echoed. */
    @Override
    public char[] readPassword(String prompt) {
        return read(prompt, NO_ECHO).toCharArray();
    }

    @Override
    public int selectOne(String question, List<SelectorOption> options, int start) {
        try {
            return new TerminalSelector(this.terminal, this.style.get()).selectOne(question, options, start);
        } finally {
            this.output.lineTyped(this.style.get().airy());
        }
    }

    @Override
    public Set<Integer> selectMany(String question, List<SelectorOption> options, Set<Integer> checked) {
        try {
            return new TerminalSelector(this.terminal, this.style.get()).selectMany(question, options, checked);
        } finally {
            this.output.lineTyped(this.style.get().airy());
        }
    }

    private String read(String prompt, Character mask) {
        // what the session wrote before goes on the screen before the prompt
        this.output.flush();
        try {
            return this.lineReader.readLine(literal(prompt), mask);
        } catch (UserInterruptException | EndOfFileException e) {
            throw new CommandCancelledException();
        } finally {
            this.output.lineTyped(this.style.get().airy());
        }
    }

    /** The prompt as JLine writes it: a percent sign would otherwise start one of its prompt patterns. */
    static String literal(String prompt) {
        return prompt == null ? "" : prompt.replace("%", "%%");
    }
}
