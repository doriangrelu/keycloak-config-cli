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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.jline.terminal.Terminal;
import org.jline.terminal.impl.ExternalTerminal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(value = 30, unit = TimeUnit.SECONDS)
class TerminalInputReaderTest {

    private final ByteArrayOutputStream output = new ByteArrayOutputStream();

    /** A reader on a terminal where the keys are typed once the prompt is on the screen. */
    private TerminalInputReader reader(String prompt, String keys) throws Exception {
        return new TerminalInputReader(terminal(new KeysAfterPrompt(this.output, prompt, keys)));
    }

    // Built directly: TerminalBuilder probes providers by starting processes, which hangs where no usable shell exists
    private Terminal terminal(InputStream keys) throws Exception {
        return new ExternalTerminal("test", "xterm-256color", keys, this.output, StandardCharsets.UTF_8);
    }

    private String printed() {
        return this.output.toString(StandardCharsets.UTF_8);
    }

    @Test
    void readsALineAndWritesThePromptOnce() throws Exception {
        assertThat(reader("? Client id: ", "shop-web\r").readInput("? Client id: "))
                .isEqualTo("shop-web");

        String printed = printed();
        assertThat(printed).contains("? Client id: ");
        assertThat(printed.indexOf("? Client id: ")).isEqualTo(printed.lastIndexOf("? Client id: "));
    }

    @Test
    void theBackspaceOfAWindowsConsoleErasesTheLastCharacter() throws Exception {
        // on a Windows console with TERM=xterm-256color, JLine turns Backspace into U+FFFF (Git Bash)
        assertThat(reader("? Client id: ", "shop-webx\uFFFF\r").readInput("? Client id: "))
                .isEqualTo("shop-web");
        assertThat(printed()).doesNotContain("\uFFFF");
    }

    @Test
    void aPercentSignInThePromptIsWrittenAsIs() throws Exception {
        assertThat(reader("? Folder 100%d: ", "x\r").readInput("? Folder 100%d: "))
                .isEqualTo("x");
    }

    @Test
    void aPasswordIsReadWithoutEcho() throws Exception {
        assertThat(reader("? Password: ", "s3cret\r").readPassword("? Password: "))
                .containsExactly("s3cret".toCharArray());

        assertThat(printed()).contains("? Password: ").doesNotContain("s3cret");
    }

    @Test
    void aBackslashIsKeptAsTyped() throws Exception {
        assertThat(reader("? Folder: ", "C:\\x\r").readInput("? Folder: ")).isEqualTo("C:\\x");
    }

    @Test
    void anExclamationMarkIsNotAHistoryEvent() throws Exception {
        assertThat(reader("? Description: ", "a!b\r").readInput("? Description: "))
                .isEqualTo("a!b");
    }

    @Test
    void aPasswordKeepsItsBackslashesAndExclamationMarks() throws Exception {
        assertThat(reader("? Password: ", "p!ss\\word\r").readPassword("? Password: "))
                .containsExactly("p!ss\\word".toCharArray());
    }

    @Test
    void controlCCancelsTheCommand() throws Exception {
        TerminalInputReader reader = reader("? Client id: ", "\003");

        assertThatThrownBy(() -> reader.readInput("? Client id: "))
                .isInstanceOf(CommandCancelledException.class)
                .hasMessage("Command cancelled.");
    }

    @Test
    void controlCCancelsAPassword() throws Exception {
        TerminalInputReader reader = reader("? Password: ", "\003");

        assertThatThrownBy(() -> reader.readPassword("? Password: ")).isInstanceOf(CommandCancelledException.class);
    }

    @Test
    void theEndOfInputCancelsTheCommand() throws Exception {
        TerminalInputReader reader = new TerminalInputReader(terminal(new ByteArrayInputStream(new byte[0])));

        assertThatThrownBy(() -> reader.readInput("? Client id: ")).isInstanceOf(CommandCancelledException.class);
    }

    @Test
    void itChoosesInAList() throws Exception {
        SelectingReader reader = new TerminalInputReader(
                terminal(new ByteArrayInputStream("\033[B\r".getBytes(StandardCharsets.UTF_8))));

        assertThat(reader.selectOne(
                        "Type", List.of(new SelectorOption("a", "first"), new SelectorOption("b", "second")), 0))
                .isEqualTo(1);
    }
}
