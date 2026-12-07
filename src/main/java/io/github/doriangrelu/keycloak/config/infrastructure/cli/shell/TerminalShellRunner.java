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

import java.io.PrintWriter;
import java.nio.charset.Charset;
import java.util.Objects;
import org.jline.terminal.Terminal;
import org.springframework.shell.core.InputReader;
import org.springframework.shell.core.InteractiveShellRunner;
import org.springframework.shell.core.command.CommandParser;
import org.springframework.shell.core.command.CommandRegistry;

/**
 * The interactive session on a JLine terminal (US-011-02): the loop of Spring Shell, with the commands read by
 * {@link TerminalInputProvider}, the questions answered by {@link TerminalInputReader} and the output written on the
 * terminal. An abandoned command is reported by the loop like any failure: {@code Unable to run command …: Command
 * cancelled.}
 */
final class TerminalShellRunner extends InteractiveShellRunner {

    private final Terminal terminal;
    private final TerminalInputReader reader;

    TerminalShellRunner(
            Terminal terminal, ShellPrompt prompt, CommandParser commandParser, CommandRegistry commandRegistry) {
        super(new TerminalInputProvider(terminal, prompt), commandParser, commandRegistry);
        this.terminal = Objects.requireNonNull(terminal, "terminal");
        this.reader = new TerminalInputReader(terminal);
    }

    @Override
    public void print(String message) {
        this.terminal.writer().println(message);
    }

    @Override
    public void flush() {
        this.terminal.writer().flush();
    }

    /** The encoding of the terminal, which tells whether it can write the symbols. */
    Charset charset() {
        return this.terminal.encoding();
    }

    @Override
    public PrintWriter getWriter() {
        return this.terminal.writer();
    }

    @Override
    public InputReader getReader() {
        return this.reader;
    }
}
