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
import java.nio.charset.StandardCharsets;
import org.jline.terminal.Terminal;
import org.jline.terminal.impl.DumbTerminal;
import org.jline.terminal.impl.ExternalTerminal;
import org.junit.jupiter.api.Test;

class ShellTerminalTest {

    @Test
    void aDumbTerminalIsNotInteractive() throws Exception {
        try (ShellTerminal shell = ShellTerminal.of(
                new DumbTerminal(new ByteArrayInputStream(new byte[0]), new ByteArrayOutputStream()))) {
            assertThat(shell.interactive()).isFalse();
        }
    }

    @Test
    void aRealTerminalTypeIsInteractive() throws Exception {
        // Built directly: TerminalBuilder probes providers by starting processes, which hangs for minutes where no
        // usable shell exists (Git Bash)
        Terminal terminal = new ExternalTerminal(
                "test",
                "xterm-256color",
                new ByteArrayInputStream(new byte[0]),
                new ByteArrayOutputStream(),
                StandardCharsets.UTF_8);
        try (ShellTerminal shell = ShellTerminal.of(terminal)) {
            assertThat(shell.interactive()).isTrue();
            assertThat(shell.terminal()).isSameAs(terminal);
        }
    }

    @Test
    void theSystemTerminalNeverThrows() {
        try (ShellTerminal shell = ShellTerminal.system("ffm,jni")) {
            assertThat(shell.terminal()).isNotNull();
        }
    }
}
