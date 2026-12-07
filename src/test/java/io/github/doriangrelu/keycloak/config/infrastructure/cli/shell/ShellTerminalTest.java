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

    private static ShellTerminal xterm() {
        try {
            return ShellTerminal.of(new ExternalTerminal(
                    "test",
                    "xterm-256color",
                    new ByteArrayInputStream(new byte[0]),
                    new ByteArrayOutputStream(),
                    StandardCharsets.UTF_8));
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** A dumb terminal that remembers it was closed. */
    private static final class ClosedDumb {
        boolean closed;

        ShellTerminal open() {
            try {
                return ShellTerminal.of(
                        new DumbTerminal(new ByteArrayInputStream(new byte[0]), new ByteArrayOutputStream()) {
                            @Override
                            protected void doClose() throws java.io.IOException {
                                closed = true;
                                super.doClose();
                            }
                        });
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        }
    }

    @Test
    void theNativeProvidersAreTriedFirstAndAreEnoughWhenTheyFindATerminal() {
        java.util.List<String> asked = new java.util.ArrayList<>();
        ShellTerminal found = xterm();

        ShellTerminal shell = ShellTerminal.firstInteractive(providers -> {
            asked.add(String.valueOf(providers));
            return found;
        });

        assertThat(shell).isSameAs(found);
        // never the exec provider, which starts a process to probe the terminal
        assertThat(asked).containsExactly("ffm,jni");
    }

    @Test
    void withoutANativeTerminalTheDefaultProvidersAreTriedThenAndTheDumbOneIsClosed() {
        java.util.List<String> asked = new java.util.ArrayList<>();
        ClosedDumb nativeOnly = new ClosedDumb();
        ShellTerminal found = xterm();

        ShellTerminal shell = ShellTerminal.firstInteractive(providers -> {
            asked.add(String.valueOf(providers));
            return providers == null ? found : nativeOnly.open();
        });

        assertThat(shell).isSameAs(found);
        assertThat(asked).containsExactly("ffm,jni", "null");
        assertThat(nativeOnly.closed).isTrue();
    }

    @Test
    void theSystemTerminalNeverThrows() {
        try (ShellTerminal shell = ShellTerminal.system(ShellTerminal.NATIVE_PROVIDERS)) {
            assertThat(shell.terminal()).isNotNull();
        }
    }
}
