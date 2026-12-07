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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.jline.terminal.Terminal;
import org.jline.terminal.impl.ExternalTerminal;
import org.junit.jupiter.api.Test;

class TerminalSelectorTest {

    private static final List<SelectorOption> TYPES = List.of(
            new SelectorOption("Front-end application (SPA)", "runs in the browser"),
            new SelectorOption("Web application with a server", "the secret stays on the server"),
            new SelectorOption("API", "receives tokens"));

    private final ByteArrayOutputStream output = new ByteArrayOutputStream();

    // Built directly: TerminalBuilder probes providers by starting processes, which hangs where no usable shell exists
    private TerminalSelector selector(String keys) throws Exception {
        Terminal terminal = new ExternalTerminal(
                "test",
                "xterm-256color",
                new ByteArrayInputStream(keys.getBytes(StandardCharsets.UTF_8)),
                output,
                StandardCharsets.UTF_8);
        return new TerminalSelector(terminal);
    }

    private String printed() {
        return output.toString(StandardCharsets.UTF_8);
    }

    private static List<SelectorOption> twelve() {
        List<SelectorOption> options = new ArrayList<>();
        for (String label : List.of(
                "customer",
                "manager",
                "support",
                "billing",
                "reporting",
                "admin",
                "audit",
                "offline_access",
                "uma_authorization",
                "view-profile",
                "manage-account",
                "operator")) {
            options.add(new SelectorOption(label, "realm"));
        }
        return options;
    }

    @Test
    void downThenEnterChoosesTheSecond() throws Exception {
        assertThat(selector("\033[B\r").selectOne("Application type", TYPES, 0)).isEqualTo(1);
        assertThat(printed()).contains("? Application type: Web application with a server");
    }

    @Test
    void enterChoosesTheStart() throws Exception {
        assertThat(selector("\r").selectOne("Application type", TYPES, 2)).isEqualTo(2);
    }

    @Test
    void upFromTheFirstGoesToTheLast() throws Exception {
        assertThat(selector("\033[A\r").selectOne("Application type", TYPES, 0)).isEqualTo(TYPES.size() - 1);
    }

    @Test
    void spaceChecksAndUnchecks() throws Exception {
        List<SelectorOption> roles =
                List.of(new SelectorOption("customer", "realm"), new SelectorOption("manager", "realm"));
        assertThat(selector(" \033[B \r").selectMany("Roles", roles, Set.of(0))).containsExactly(1);
        assertThat(printed()).contains("? Roles: manager");
    }

    @Test
    void noneCheckedSaysNone() throws Exception {
        List<SelectorOption> roles = List.of(new SelectorOption("customer", "realm"));
        assertThat(selector("\r").selectMany("Roles", roles, Set.of())).isEmpty();
        assertThat(printed()).contains("? Roles: none");
    }

    @Test
    void aLongListFiltersByTyping() throws Exception {
        List<SelectorOption> options = twelve();
        assertThat(selector("audit\r").selectOne("Role", options, 0)).isEqualTo(6);
    }

    @Test
    void aFilterWithNoMatchKeepsTheListAndSelectsNothing() throws Exception {
        List<SelectorOption> options = twelve();
        assertThat(selector("zzz\r\177\177\177\r").selectOne("Role", options, 0))
                .isEqualTo(0);
        assertThat(printed()).contains("(no match)");
    }

    @Test
    void ctrlCCancels() {
        assertThatThrownBy(() -> selector("\003").selectOne("Application type", TYPES, 0))
                .isInstanceOf(CommandCancelledException.class)
                .hasMessage("Command cancelled.");
    }

    @Test
    void doubleEscapeCancels() {
        assertThatThrownBy(() -> selector("\033\033").selectMany("Roles", TYPES, Set.of()))
                .isInstanceOf(CommandCancelledException.class);
    }

    @Test
    void endOfInputCancels() {
        assertThatThrownBy(() -> selector("").selectOne("Application type", TYPES, 0))
                .isInstanceOf(CommandCancelledException.class);
    }

    @Test
    void aSingleOptionAndAnOutOfRangeStart() throws Exception {
        List<SelectorOption> one = List.of(new SelectorOption("only", "the only one"));
        assertThat(selector("\r").selectOne("Pick", one, 5)).isEqualTo(0);
    }

    @Test
    void theHelpLineIsShown() throws Exception {
        selector("\r").selectOne("Application type", TYPES, 0);
        assertThat(printed()).contains("↑↓ choose · Enter confirm");
    }

    @Test
    void theMultipleHelpLineOfALongListMentionsTheFilter() throws Exception {
        selector("\r").selectMany("Roles", twelve(), Set.of());
        assertThat(printed()).contains("↑↓ move · Space check · Enter confirm · type to filter");
    }
}
