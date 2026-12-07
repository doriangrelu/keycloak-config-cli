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

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class ShellCommandConfigurationTest {

    /** What the launcher writes, on a standard output that encodes with this charset. */
    private static byte[] written(final Charset charset, final String text) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintWriter out = ShellCommandConfiguration.shellOutput(new PrintStream(bytes, true, charset));

        out.println(text);

        return bytes.toByteArray();
    }

    @Test
    void theOutputUsesTheEncodingOfTheConsole() {
        // a Windows console on code page 850, as PowerShell has by default
        Charset console = Charset.forName("IBM850");

        assertThat(written(console, "réviseur")).isEqualTo(("réviseur" + System.lineSeparator()).getBytes(console));
    }

    @Test
    void aUtf8OutputKeepsEveryCharacter() {
        assertThat(new String(written(StandardCharsets.UTF_8, "réviseur — ✔"), StandardCharsets.UTF_8))
                .isEqualTo("réviseur — ✔" + System.lineSeparator());
    }
}
