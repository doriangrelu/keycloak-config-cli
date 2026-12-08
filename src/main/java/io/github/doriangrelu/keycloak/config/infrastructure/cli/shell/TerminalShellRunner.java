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
import java.util.regex.Pattern;
import org.jline.terminal.Terminal;
import org.springframework.shell.core.InputReader;
import org.springframework.shell.core.InteractiveShellRunner;
import org.springframework.shell.core.command.CommandParser;
import org.springframework.shell.core.command.CommandRegistry;

/**
 * The interactive session on a JLine terminal (US-011-02): the loop of Spring Shell, with the commands read by
 * {@link TerminalInputProvider}, the questions answered by {@link TerminalInputReader} and the output written on the
 * terminal, in the style of the session. A command that fails is reported as {@code ✖ <message>}, in red, rather than
 * with the words of Spring Shell ({@code Unable to run command …: <message>}); an abandoned command as
 * {@code Command cancelled.}, in grey.
 */
final class TerminalShellRunner extends InteractiveShellRunner {

    /** How the loop of Spring Shell starts the report of a command that failed, before its name. */
    private static final String FAILURE = "Unable to run command ";

    private static final String CANCELLED = new CommandCancelledException().getMessage();

    /** How the loop of Spring Shell reports an unknown command, before it lists the commands. */
    private static final Pattern UNKNOWN = Pattern.compile("Command .+ not found");

    private final Terminal terminal;
    private final ShellPrompt prompt;
    private final TerminalOutput output;
    private final TerminalInputReader reader;

    TerminalShellRunner(
            Terminal terminal, ShellPrompt prompt, CommandParser commandParser, CommandRegistry commandRegistry) {
        this(terminal, prompt, commandParser, commandRegistry, new TerminalOutput(terminal));
    }

    private TerminalShellRunner(
            Terminal terminal,
            ShellPrompt prompt,
            CommandParser commandParser,
            CommandRegistry commandRegistry,
            TerminalOutput output) {
        super(new TerminalInputProvider(terminal, prompt, output), commandParser, commandRegistry);
        this.terminal = Objects.requireNonNull(terminal, "terminal");
        this.prompt = prompt;
        this.output = output;
        this.reader = new TerminalInputReader(terminal, prompt::style, output);
    }

    /**
     * The message as the session shows it: the failure of a command reported by Spring Shell becomes {@code ✖} and its
     * message, which follows the first {@code ": "} after the name of the command; an abandoned command is not an error.
     */
    static String shown(String message, ShellStyle style) {
        if (HelpColours.isCommandList(message)) {
            return HelpColours.commands(message, style);
        }
        if (message != null && UNKNOWN.matcher(message).matches()) {
            return style.paint(Tone.ERROR, style.fail() + " " + message);
        }
        if (message == null || !message.startsWith(FAILURE)) {
            return message;
        }
        int separator = message.indexOf(": ", FAILURE.length());
        String reason = separator < 0 ? message : message.substring(separator + 2);
        if (reason.equals(CANCELLED)) {
            return style.paint(Tone.MUTED, reason);
        }
        return style.paint(Tone.ERROR, style.fail() + " " + reason);
    }

    @Override
    public void print(String message) {
        this.output.writer().println(shown(message, this.prompt.style()));
    }

    @Override
    public void flush() {
        this.output.writer().flush();
    }

    /** The encoding of the terminal, which tells whether it can write the symbols. */
    Charset charset() {
        return this.terminal.encoding();
    }

    @Override
    public PrintWriter getWriter() {
        return this.output.writer();
    }

    @Override
    public InputReader getReader() {
        return this.reader;
    }
}
