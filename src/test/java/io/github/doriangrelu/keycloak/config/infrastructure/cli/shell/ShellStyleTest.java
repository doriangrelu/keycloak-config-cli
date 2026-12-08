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

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import org.jline.utils.AttributedStyle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class ShellStyleTest {

    private static final String ESC = "\u001b";

    @ParameterizedTest
    @EnumSource(Tone.class)
    void plainNeverWritesAnEscape(final Tone tone) {
        assertThat(ShellStyle.plain().paint(tone, "text")).isEqualTo("text");
    }

    @Test
    void plainIsNeitherColouredNorAiry() {
        assertThat(ShellStyle.plain().colours()).isFalse();
        assertThat(ShellStyle.plain().airy()).isFalse();
    }

    @ParameterizedTest
    @EnumSource(Tone.class)
    void noColorWins(final Tone tone) {
        ShellStyle style = ShellStyle.of(true, true, StandardCharsets.UTF_8);

        assertThat(style.paint(tone, "text")).doesNotContain(ESC);
        assertThat(style.colours()).isFalse();
        assertThat(style.airy()).isTrue();
    }

    @Test
    void notInteractiveHasNoColourEvenWithoutNoColor() {
        ShellStyle style = ShellStyle.of(false, false, StandardCharsets.UTF_8);

        assertThat(style.colours()).isFalse();
        assertThat(style.paint(Tone.ERROR, "x")).isEqualTo("x");
    }

    @Test
    void aPaintedTextEndsWithAReset() {
        ShellStyle style = ShellStyle.of(true, false, StandardCharsets.UTF_8);

        assertThat(style.paint(Tone.SUCCESS, "x")).isEqualTo("\u001b[32mx\u001b[0m");
        assertThat(style.paint(Tone.WARNING, "x")).isEqualTo("\u001b[33mx\u001b[0m");
        assertThat(style.paint(Tone.ERROR, "x")).isEqualTo("\u001b[31mx\u001b[0m");
        assertThat(style.paint(Tone.REALM, "x")).isEqualTo("\u001b[36mx\u001b[0m");
        assertThat(style.paint(Tone.TARGET, "x")).isEqualTo("\u001b[35mx\u001b[0m");
        assertThat(style.paint(Tone.NAME, "x")).isEqualTo("\u001b[1;36mx\u001b[0m");
        assertThat(style.paint(Tone.TITLE, "x")).isEqualTo("\u001b[1mx\u001b[0m");
        assertThat(style.paint(Tone.MUTED, "x")).isEqualTo("\u001b[90mx\u001b[0m");
    }

    @Test
    void aPercentOrAnEscapeInTheTextIsKept() {
        String text = "100% %s \u001b[31m";

        assertThat(ShellStyle.of(true, false, StandardCharsets.UTF_8).paint(Tone.NAME, text))
                .isEqualTo("\u001b[1;36m" + text + "\u001b[0m");
        assertThat(ShellStyle.plain().paint(Tone.NAME, text)).isEqualTo(text);
    }

    @Test
    void symbolsFollowTheCharset() {
        ShellStyle utf8 = ShellStyle.of(true, false, StandardCharsets.UTF_8);

        assertThat(utf8.ok()).isEqualTo("\u2714");
        assertThat(utf8.warn()).isEqualTo("\u26a0");
        assertThat(utf8.fail()).isEqualTo("\u2716");
        assertThat(utf8.pointer()).isEqualTo("\u276f");
    }

    @ParameterizedTest
    @ValueSource(strings = {"IBM850", "windows-1252", "US-ASCII"})
    void symbolsFallBackToLettersWhenTheCharsetCannotWriteThem(final String name) {
        ShellStyle style = ShellStyle.of(true, false, Charset.forName(name));

        assertThat(style.ok()).isEqualTo("OK");
        assertThat(style.warn()).isEqualTo("!");
        assertThat(style.fail()).isEqualTo("X");
        assertThat(style.pointer()).isEqualTo(">");
    }

    @Test
    void symbolsAreWrittenWithoutColoursToo() {
        assertThat(ShellStyle.plain().ok()).isEqualTo("\u2714");
    }

    @Test
    void attributesAreDefaultWithoutColours() {
        for (Tone tone : Tone.values()) {
            assertThat(ShellStyle.plain().attributes(tone)).isEqualTo(AttributedStyle.DEFAULT);
        }
    }

    @Test
    void attributesCarryTheColourWhenColoured() {
        ShellStyle style = ShellStyle.of(true, false, StandardCharsets.UTF_8);

        for (Tone tone : Tone.values()) {
            assertThat(style.attributes(tone)).isNotEqualTo(AttributedStyle.DEFAULT);
        }
        assertThat(style.attributes(Tone.SUCCESS)).isEqualTo(AttributedStyle.DEFAULT.foreground(AttributedStyle.GREEN));
        assertThat(style.attributes(Tone.NAME))
                .isEqualTo(AttributedStyle.DEFAULT.bold().foreground(AttributedStyle.CYAN));
    }
}
