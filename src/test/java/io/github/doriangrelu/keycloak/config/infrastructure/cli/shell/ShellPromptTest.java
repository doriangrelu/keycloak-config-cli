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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.doriangrelu.keycloak.config.application.definition.Connection;
import io.github.doriangrelu.keycloak.config.domain.definition.GrantType;
import io.github.doriangrelu.keycloak.config.domain.definition.Target;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ShellPromptTest {

    private static final String RESET = "\u001b[0m";

    private final ShellSession session = new ShellSession();

    private void connectTo(final String name) {
        Connection connection = mock(Connection.class);
        when(connection.target())
                .thenReturn(new Target(
                        name,
                        "https://keycloak.example.org",
                        "master",
                        "admin-cli",
                        GrantType.PASSWORD,
                        Optional.of("admin"),
                        true,
                        Duration.ofSeconds(3)));
        this.session.connect(connection);
    }

    @Test
    void withoutColoursThePromptIsUnchanged() {
        this.session.open("shop");
        connectTo("dev");

        assertThat(new ShellPrompt(this.session).text()).isEqualTo("kcc:shop@dev>");
    }

    @Test
    void theRealmIsCyanAndTheTargetMagenta() {
        this.session.useStyle(ShellStyle.of(true, false, StandardCharsets.UTF_8));
        this.session.open("shop");
        connectTo("dev");

        assertThat(new ShellPrompt(this.session).text())
                .isEqualTo("kcc:\u001b[36mshop" + RESET + "\u001b[35m@dev" + RESET + ">");
    }

    @Test
    void noColorKeepsThePromptPlain() {
        this.session.useStyle(ShellStyle.of(true, true, StandardCharsets.UTF_8));
        this.session.open("shop");
        connectTo("dev");

        assertThat(new ShellPrompt(this.session).text()).isEqualTo("kcc:shop@dev>");
    }

    @Test
    void aFolderWithAPercentOrAnEscapeIsWrittenAsItIsAndItsColourStops() {
        this.session.useStyle(ShellStyle.of(true, false, StandardCharsets.UTF_8));
        this.session.open("100%d-\u001b[31m-folder");

        assertThat(new ShellPrompt(this.session).text())
                .isEqualTo("kcc:\u001b[36m100%d-\u001b[31m-folder" + RESET + ">");
    }
}
