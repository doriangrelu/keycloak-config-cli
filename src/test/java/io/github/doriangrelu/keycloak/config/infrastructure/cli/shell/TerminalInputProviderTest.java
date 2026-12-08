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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import org.jline.terminal.Terminal;
import org.jline.terminal.impl.ExternalTerminal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(value = 30, unit = TimeUnit.SECONDS)
class TerminalInputProviderTest {

    private final ByteArrayOutputStream output = new ByteArrayOutputStream();
    private final ShellSession session = new ShellSession();

    // Built directly: TerminalBuilder probes providers by starting processes, which hangs where no usable shell exists
    private TerminalInputProvider provider(String keys) throws Exception {
        return provider(new ByteArrayInputStream(keys.getBytes(StandardCharsets.UTF_8)));
    }

    private TerminalInputProvider provider(InputStream keys) throws Exception {
        Terminal terminal = new ExternalTerminal("test", "xterm-256color", keys, this.output, StandardCharsets.UTF_8);
        return new TerminalInputProvider(terminal, new ShellPrompt(this.session));
    }

    private String printed() {
        return this.output.toString(StandardCharsets.UTF_8);
    }

    @Test
    void theBackspaceOfAWindowsConsoleErasesTheLastCharacter() throws Exception {
        // on a Windows console with TERM=xterm-256color, JLine turns Backspace into U+FFFF (Git Bash)
        assertThat(provider("realm listx\uFFFF\r").readInput()).isEqualTo("realm list");
    }

    @Test
    void thePromptFollowsTheSession() throws Exception {
        TerminalInputProvider provider = provider("realm list\rrealm show\r");

        assertThat(provider.readInput()).isEqualTo("realm list");
        assertThat(printed()).contains("kcc> ").doesNotContain("kcc:shop> ");
        this.session.open("shop");
        assertThat(provider.readInput()).isEqualTo("realm show");
        assertThat(printed()).contains("kcc:shop> ");
    }

    @Test
    void aPercentSignInThePromptIsNeverAPattern() throws Exception {
        this.session.open("100%d-folder");

        assertThat(provider("realm show\r").readInput()).isEqualTo("realm show");
        assertThat(printed()).contains("kcc:100%d-folder> ");
    }

    @Test
    void aCommandIsReadAsTypedWithItsExclamationMarksAndBackslashes() throws Exception {
        TerminalInputProvider provider = provider("role create --description \"Admin!\"\rrealm open C:\\work\r");

        assertThat(provider.readInput()).isEqualTo("role create --description \"Admin!\"");
        assertThat(provider.readInput()).isEqualTo("realm open C:\\work");
    }

    @Test
    void anExclamationMarkNeverRecallsAnEarlierCommand() throws Exception {
        TerminalInputProvider provider = provider("realm list\rrole create !realm\rrole create !zz\r");

        assertThat(provider.readInput()).isEqualTo("realm list");
        assertThat(provider.readInput()).isEqualTo("role create !realm");
        assertThat(provider.readInput()).isEqualTo("role create !zz");
    }

    @Test
    void controlCClearsTheLine() throws Exception {
        assertThat(provider(new KeysAfterPrompt(this.output, "kcc> ", "realm li\003"))
                        .readInput())
                .isEmpty();
    }

    @Test
    void theEndOfInputEndsTheSession() throws Exception {
        assertThat(provider("").readInput()).isNull();
    }

    @Test
    void aColouredPromptKeepsAPercentSignOfTheFolder() throws Exception {
        this.session.useStyle(ShellStyle.of(true, false, StandardCharsets.UTF_8));
        this.session.open("100%d-folder");

        assertThat(provider("realm show\r").readInput()).isEqualTo("realm show");

        assertThat(printed()).contains("\u001b[36m100%d-folder");
        assertThat(printed().replaceAll("\u001b\\[[0-9;]*m", "")).contains("kcc:100%d-folder> ");
    }
}
