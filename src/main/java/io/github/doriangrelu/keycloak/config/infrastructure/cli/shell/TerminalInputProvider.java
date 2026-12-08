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

import java.util.Objects;
import org.jline.reader.EndOfFileException;
import org.jline.reader.LineReader;
import org.jline.reader.LineReaderBuilder;
import org.jline.reader.UserInterruptException;
import org.jline.terminal.Terminal;
import org.springframework.shell.core.InputProvider;

/**
 * Reads the commands of an interactive session on a JLine terminal (US-011-02), after the prompt of the moment. The
 * commands typed are kept in a history in memory only. Ctrl+C clears the line, Ctrl+D ends the session. In an airy
 * style, what a command writes is set between two blank lines.
 */
final class TerminalInputProvider implements InputProvider {

    private final ShellPrompt prompt;
    private final TerminalOutput output;
    private final LineReader lineReader;

    /** Whether a command was read: what it wrote is followed by a blank line before the next prompt. */
    private boolean commandRead;

    TerminalInputProvider(Terminal terminal, ShellPrompt prompt) {
        this(terminal, prompt, new TerminalOutput(terminal));
    }

    TerminalInputProvider(Terminal terminal, ShellPrompt prompt, TerminalOutput output) {
        this.prompt = Objects.requireNonNull(prompt, "prompt");
        this.output = Objects.requireNonNull(output, "output");
        this.lineReader = ShellTerminal.erasingWithWindowsBackspace(LineReaderBuilder.builder()
                .terminal(Objects.requireNonNull(terminal, "terminal"))
                // a command is taken as typed: no backslash removed, no "!" read as a history event
                .option(LineReader.Option.DISABLE_EVENT_EXPANSION, true)
                .build());
    }

    /** The command typed; empty when the line was cleared (the session ignores it); null at the end of input. */
    @Override
    public String readInput() {
        boolean airy = this.prompt.style().airy();
        if (airy && this.commandRead) {
            this.output.separate();
        }
        this.commandRead = false;
        String command;
        try {
            // the prompt holds names typed by the user: a percent sign in them is never a pattern of JLine
            command = this.lineReader.readLine(TerminalInputReader.literal(this.prompt.text() + " "));
        } catch (UserInterruptException e) {
            return "";
        } catch (EndOfFileException e) {
            return null;
        }
        this.output.lineTyped();
        if (airy && !command.isBlank()) {
            this.commandRead = true;
            this.output.separate();
        }
        return command;
    }
}
