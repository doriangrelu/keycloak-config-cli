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

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import org.jline.utils.AttributedStyle;

/**
 * How the shell presents its output, decided once per session (ADR-013): colours and an airy layout in an interactive
 * terminal only, never with {@code NO_COLOR}; symbols that the output encoding can write, plain letters otherwise.
 */
public final class ShellStyle {

    private static final String RESET = "\u001b[0m";

    private final boolean interactive;
    private final boolean colours;
    private final boolean symbols;

    private ShellStyle(final boolean interactive, final boolean colours, final boolean symbols) {
        this.interactive = interactive;
        this.colours = colours;
        this.symbols = symbols;
    }

    /**
     * @param interactive whether the session runs on an interactive JLine terminal
     * @param noColor whether {@code NO_COLOR} asks for no colour
     * @param charset the encoding of the output, which tells whether the symbols can be written
     */
    public static ShellStyle of(final boolean interactive, final boolean noColor, final Charset charset) {
        Objects.requireNonNull(charset, "charset");
        boolean unicode = canWrite(charset, "\u2714\u26a0\u2716\u276f");
        return new ShellStyle(interactive, interactive && !noColor, unicode);
    }

    /** No colour and a compact layout: scripts, single commands and tests. */
    public static ShellStyle plain() {
        return of(false, true, StandardCharsets.UTF_8);
    }

    private static boolean canWrite(final Charset charset, final String text) {
        return charset.canEncode() && charset.newEncoder().canEncode(text);
    }

    /** The text in the colour of the tone, which never carries over to what follows; unchanged without colours. */
    public String paint(final Tone tone, final String text) {
        if (!this.colours) {
            return text;
        }
        return "\u001b[" + code(tone) + "m" + text + RESET;
    }

    /** The JLine style of the tone, for text that JLine draws itself; the default style without colours. */
    public AttributedStyle attributes(final Tone tone) {
        if (!this.colours) {
            return AttributedStyle.DEFAULT;
        }
        return switch (tone) {
            case SUCCESS -> AttributedStyle.DEFAULT.foreground(AttributedStyle.GREEN);
            case WARNING -> AttributedStyle.DEFAULT.foreground(AttributedStyle.YELLOW);
            case ERROR -> AttributedStyle.DEFAULT.foreground(AttributedStyle.RED);
            case REALM -> AttributedStyle.DEFAULT.foreground(AttributedStyle.CYAN);
            case TARGET -> AttributedStyle.DEFAULT.foreground(AttributedStyle.MAGENTA);
            case NAME -> AttributedStyle.DEFAULT.bold().foreground(AttributedStyle.CYAN);
            case TITLE -> AttributedStyle.DEFAULT.bold();
            case MUTED -> AttributedStyle.DEFAULT.foreground(AttributedStyle.BRIGHT + AttributedStyle.BLACK);
        };
    }

    private static String code(final Tone tone) {
        return switch (tone) {
            case SUCCESS -> "32";
            case WARNING -> "33";
            case ERROR -> "31";
            case REALM -> "36";
            case TARGET -> "35";
            case NAME -> "1;36";
            case TITLE -> "1";
            case MUTED -> "90";
        };
    }

    public boolean colours() {
        return this.colours;
    }

    /** Whether the layout is airy: blank lines around questions and results, in an interactive session only. */
    public boolean airy() {
        return this.interactive;
    }

    public String ok() {
        return this.symbols ? "\u2714" : "OK";
    }

    public String warn() {
        return this.symbols ? "\u26a0" : "!";
    }

    public String fail() {
        return this.symbols ? "\u2716" : "X";
    }

    public String pointer() {
        return this.symbols ? "\u276f" : ">";
    }
}
