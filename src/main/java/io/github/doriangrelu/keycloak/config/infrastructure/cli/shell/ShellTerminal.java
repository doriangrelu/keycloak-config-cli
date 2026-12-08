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
import java.util.Map;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.jline.reader.LineReader;
import org.jline.reader.Widget;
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
     * What JLine reads for Backspace on a Windows console whose {@code TERM} is {@code xterm-256color} (Git Bash, the
     * terminals of editors): the key is sent as the {@code kbs} capability of that type, {@code ^?}, which JLine 3.30
     * decodes as U+FFFF instead of DEL. A key map binds only ASCII keys: U+FFFF reaches the insertion of what is typed.
     */
    static final String WINDOWS_BACKSPACE = "\uFFFF";

    /**
     * The line reader, with {@link #WINDOWS_BACKSPACE} erasing the character before the cursor, as Backspace does,
     * instead of being inserted.
     */
    static LineReader erasingWithWindowsBackspace(LineReader lineReader) {
        Map<String, Widget> widgets = lineReader.getWidgets();
        Widget insert = widgets.get(LineReader.SELF_INSERT);
        Widget erase = widgets.get(LineReader.BACKWARD_DELETE_CHAR);
        widgets.put(
                LineReader.SELF_INSERT,
                () -> WINDOWS_BACKSPACE.equals(lineReader.getLastBinding()) ? erase.apply() : insert.apply());
        return lineReader;
    }

    private final Terminal terminal;

    private ShellTerminal(Terminal terminal) {
        this.terminal = terminal;
    }

    /** The providers that find a terminal without starting a process. */
    static final String NATIVE_PROVIDERS = "ffm,jni";

    /**
     * The system terminal; never fails: when JLine cannot open one, the result is a dumb terminal. The native providers
     * are tried first. Only when they find no terminal are JLine's default providers tried, {@code exec} among them:
     * Git Bash (mintty) is a Cygwin pty that the native providers do not see as a console, and JLine only reaches it
     * through {@code exec}, which starts a process to probe it.
     */
    static ShellTerminal system() {
        return firstInteractive(ShellTerminal::system);
    }

    /**
     * The terminal that {@code open} gives for the native providers when it is interactive; otherwise that one is
     * closed and the terminal of the default providers ({@code null}) is returned, interactive or not.
     */
    static ShellTerminal firstInteractive(Function<String, ShellTerminal> open) {
        ShellTerminal nativeOnly = open.apply(NATIVE_PROVIDERS);
        if (nativeOnly.interactive()) {
            return nativeOnly;
        }
        nativeOnly.close();
        return open.apply(null);
    }

    /** As {@link #system()}, with the given JLine providers (comma-separated), or the defaults when null. */
    static ShellTerminal system(String providers) {
        JLINE_LOGGER.setLevel(Level.OFF);
        try {
            TerminalBuilder builder =
                    TerminalBuilder.builder().system(true).dumb(true).encoding(StandardCharsets.UTF_8);
            if (providers != null) {
                builder.provider(providers);
            }
            return new ShellTerminal(builder.build());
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
