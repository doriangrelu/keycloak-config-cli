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
import java.util.function.Supplier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.shell.core.ShellRunner;
import org.springframework.shell.core.command.CommandParser;
import org.springframework.shell.core.command.CommandRegistry;

/**
 * Chooses the runner of an interactive session (US-011-02). The terminal is opened here only, when a session starts:
 * never for {@code shell.command} or {@code shell.script}. A real terminal gets the JLine runner; a dumb one (redirected
 * input) is closed at once and the session keeps the line reading of Spring Shell.
 */
final class InteractiveRunners {

    private final Supplier<ShellTerminal> terminals;
    private final ObjectProvider<ShellRunner> springShellRunner;
    private final ShellPrompt prompt;
    private final CommandParser parser;
    private final CommandRegistry registry;
    private ShellTerminal opened;

    /**
     * @param terminals opens the terminal of the session: {@link ShellTerminal#system()} in production
     * @param springShellRunner the runner of Spring Shell, for a session without a real terminal
     */
    InteractiveRunners(
            Supplier<ShellTerminal> terminals,
            ObjectProvider<ShellRunner> springShellRunner,
            ShellPrompt prompt,
            CommandParser parser,
            CommandRegistry registry) {
        this.terminals = Objects.requireNonNull(terminals, "terminals");
        this.springShellRunner = Objects.requireNonNull(springShellRunner, "springShellRunner");
        this.prompt = Objects.requireNonNull(prompt, "prompt");
        this.parser = Objects.requireNonNull(parser, "parser");
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    /** Opens the terminal and gives the runner of the session; {@link #close()} gives the terminal back. */
    ShellRunner open() {
        close();
        ShellTerminal terminal = this.terminals.get();
        if (!terminal.interactive()) {
            terminal.close();
            return this.springShellRunner.getObject();
        }
        this.opened = terminal;
        return new TerminalShellRunner(terminal.terminal(), this.prompt, this.parser, this.registry);
    }

    /** Closes the terminal of the session, if one is open. */
    void close() {
        ShellTerminal terminal = this.opened;
        this.opened = null;
        if (terminal != null) {
            terminal.close();
        }
    }
}
