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
import java.io.Writer;
import java.util.Objects;
import org.jline.terminal.Terminal;

/**
 * What the session writes on its terminal (US-011-03), which never shows two blank lines in a row: the blank line after
 * a command and the one before its first question make one. It counts the line ends at the end of what it wrote; the
 * line reader and the list write on the terminal directly, and say when a line was typed.
 */
final class TerminalOutput extends Writer {

    private final PrintWriter terminal;
    private final PrintWriter writer;

    /** The line ends at the end of the output: 0 inside a line, 1 at the start of a line, 2 after a blank line. */
    private int lineEnds = 1;

    /** A carriage return not written yet: it goes with the line end that follows, or is dropped with it. */
    private boolean carriageReturn;

    /** Whether the next text written follows a blank line: an answer was typed, and what comes next is set apart. */
    private boolean separateNext;

    TerminalOutput(Terminal terminal) {
        this.terminal = Objects.requireNonNull(terminal, "terminal").writer();
        this.writer = new PrintWriter(this);
    }

    /** The writer of the session: commands, questions and messages. */
    PrintWriter writer() {
        return this.writer;
    }

    /** A line was typed and ended on the terminal: what follows starts a new line. */
    void lineTyped() {
        lineTyped(false);
    }

    /**
     * A line was typed and ended on the terminal.
     *
     * @param separated whether what is written next follows a blank line, as the result of a command after its last
     *     answer
     */
    void lineTyped(boolean separated) {
        synchronized (this.lock) {
            this.lineEnds = 1;
            this.carriageReturn = false;
            this.separateNext = separated;
        }
    }

    /** Ends the current line and leaves one blank line, unless there is one already. */
    void separate() {
        while (lineEnds() < 2) {
            this.writer.println();
        }
        this.writer.flush();
    }

    private int lineEnds() {
        synchronized (this.lock) {
            return this.lineEnds;
        }
    }

    @Override
    public void write(char[] characters, int offset, int length) {
        synchronized (this.lock) {
            StringBuilder written = new StringBuilder(length + 2);
            if (this.separateNext && length > 0) {
                // a blank line before it; a blank line it writes itself is then one too many, and dropped
                this.separateNext = false;
                while (this.lineEnds < 2) {
                    written.append(System.lineSeparator());
                    this.lineEnds++;
                }
            }
            for (int i = offset; i < offset + length; i++) {
                char character = characters[i];
                if (character == '\r') {
                    if (this.carriageReturn) {
                        written.append('\r');
                    }
                    this.carriageReturn = true;
                    continue;
                }
                if (character == '\n') {
                    if (this.lineEnds < 2) {
                        written.append(this.carriageReturn ? "\r\n" : "\n");
                        this.lineEnds++;
                    }
                    this.carriageReturn = false;
                    continue;
                }
                if (this.carriageReturn) {
                    written.append('\r');
                    this.carriageReturn = false;
                }
                written.append(character);
                this.lineEnds = 0;
            }
            this.terminal.write(written.toString());
        }
    }

    @Override
    public void flush() {
        synchronized (this.lock) {
            if (this.carriageReturn) {
                // a carriage return alone, which no line end followed
                this.terminal.write('\r');
                this.carriageReturn = false;
            }
            this.terminal.flush();
        }
    }

    /** The terminal stays open: the session closes it. */
    @Override
    public void close() {
        flush();
    }
}
