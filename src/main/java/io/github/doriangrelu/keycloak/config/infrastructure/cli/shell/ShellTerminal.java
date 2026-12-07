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

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;
import org.jline.terminal.impl.DumbTerminal;

/**
 * The JLine terminal of a shell session (US-011-02). It is opened only for an interactive session; a terminal of type
 * {@code dumb} (redirected input, no capabilities) is not interactive and the session keeps its plain line reading.
 */
final class ShellTerminal implements AutoCloseable {

    /** Held so that the level survives garbage collection: {@code java.util.logging} keeps loggers weakly. */
    private static final Logger JLINE_LOGGER = Logger.getLogger("org.jline");

    /**
     * The providers that call the operating system directly. The {@code exec} provider is left out: it starts a
     * {@code sh} or {@code stty} process to probe the terminal, which can hang for minutes where no usable shell exists
     * (Git Bash, a CI without a console); without a native provider the terminal is dumb and the session stays plain.
     */
    static final String NATIVE_PROVIDERS = "ffm,jni";

    private final Terminal terminal;

    private ShellTerminal(Terminal terminal) {
        this.terminal = terminal;
    }

    /** The system terminal; never fails: when JLine cannot open one, the result is a dumb terminal. */
    static ShellTerminal system() {
        JLINE_LOGGER.setLevel(Level.OFF);
        try {
            return new ShellTerminal(TerminalBuilder.builder()
                    .system(true)
                    .provider(NATIVE_PROVIDERS)
                    .dumb(true)
                    .encoding(StandardCharsets.UTF_8)
                    .build());
        } catch (IOException | RuntimeException | LinkageError e) {
            return new ShellTerminal(dumb());
        }
    }

    static ShellTerminal of(Terminal terminal) {
        return new ShellTerminal(terminal);
    }

    private static Terminal dumb() {
        try {
            return new DumbTerminal(System.in, System.out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Whether the terminal has the capabilities of a real one, that is, is neither dumb nor dumb-color. */
    boolean interactive() {
        String type = this.terminal.getType();
        return !Terminal.TYPE_DUMB.equals(type) && !Terminal.TYPE_DUMB_COLOR.equals(type);
    }

    Terminal terminal() {
        return this.terminal;
    }

    @Override
    public void close() {
        try {
            this.terminal.close();
        } catch (IOException e) {
            // Nothing left to release; the session is over.
        }
    }
}
