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
        return new TerminalSelector(terminal(keys));
    }

    private Terminal terminal(String keys) throws Exception {
        return terminal(new ByteArrayInputStream(keys.getBytes(StandardCharsets.UTF_8)));
    }

    private Terminal terminal(InputStream keys) throws Exception {
        return new ExternalTerminal("test", "xterm-256color", keys, output, StandardCharsets.UTF_8);
    }

    /**
     * A terminal whose keys are typed once the list is on the screen, as a user does: the list is then in raw mode, and
     * a key it swallows is not hidden by the end of the input.
     */
    private Terminal typedAfterTheList(String question, String keys) throws Exception {
        return terminal(new KeysAfterPrompt(output, "? " + question, keys));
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
    void theBackspaceOfAWindowsConsoleErasesTheLastLetterOfTheFilter() throws Exception {
        // on a Windows console with TERM=xterm-256color, JLine turns Backspace into U+FFFF (Git Bash)
        List<SelectorOption> options = twelve();
        assertThat(selector("auditx\uFFFF\r").selectOne("Role", options, 0)).isEqualTo(6);
    }

    @Test
    void aFilterWithNoMatchKeepsTheListAndSelectsNothing() throws Exception {
        List<SelectorOption> options = twelve();
        assertThat(selector("zzz\r\177\177\177\r").selectOne("Role", options, 0))
                .isEqualTo(0);
        assertThat(printed()).contains("(no match)");
    }

    // the Enter after the key answers the question when the key is swallowed: only a real cancel throws
    @Test
    void ctrlCCancels() {
        assertThatThrownBy(() -> new TerminalSelector(typedAfterTheList("Application type", "\003\r"))
                        .selectOne("Application type", TYPES, 0))
                .isInstanceOf(CommandCancelledException.class)
                .hasMessage("Command cancelled.");
    }

    @Test
    void ctrlDCancels() {
        assertThatThrownBy(() ->
                        new TerminalSelector(typedAfterTheList("Roles", "\004\r")).selectMany("Roles", TYPES, Set.of()))
                .isInstanceOf(CommandCancelledException.class);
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

    @Test
    void theListFollowsTheRealSizeOfTheTerminal() throws Exception {
        Terminal terminal = terminal("\033[B\r");
        terminal.setSize(new org.jline.terminal.Size(60, 20));
        assertThat(new TerminalSelector(terminal).selectOne("Application type", TYPES, 0))
                .isEqualTo(1);
        var moves = java.util.regex.Pattern.compile("\033\\[(\\d+)C").matcher(printed());
        while (moves.find()) {
            assertThat(Integer.parseInt(moves.group(1))).isLessThan(60);
        }
    }

    // Attributes has no equals: compare what raw mode changes
    private static String flags(Terminal terminal) {
        var attributes = terminal.getAttributes();
        return attributes.getInputFlags() + "|" + attributes.getOutputFlags() + "|" + attributes.getLocalFlags();
    }

    @Test
    void theTerminalIsGivenBackAfterAnAnswer() throws Exception {
        Terminal answered = terminal("\r");
        var before = flags(answered);
        new TerminalSelector(answered).selectOne("Pick", TYPES, 0);
        assertThat(flags(answered)).isEqualTo(before);
    }

    @Test
    void theTerminalIsGivenBackAfterACancel() throws Exception {
        Terminal cancelled = typedAfterTheList("Pick", "\003\r");
        var untouched = flags(cancelled);
        assertThatThrownBy(() -> new TerminalSelector(cancelled).selectOne("Pick", TYPES, 0))
                .isInstanceOf(CommandCancelledException.class);
        assertThat(flags(cancelled)).isEqualTo(untouched);
    }

    @Test
    void theTerminalIsGivenBackAfterAFailure() throws Exception {
        // fails once the list has started, after raw mode: the terminal itself calls getSize when it is built
        java.util.concurrent.atomic.AtomicBoolean started = new java.util.concurrent.atomic.AtomicBoolean();
        Terminal failing =
                new ExternalTerminal(
                        "test", "xterm-256color", InputStream.nullInputStream(), output, StandardCharsets.UTF_8) {
                    @Override
                    public org.jline.terminal.Size getSize() {
                        if (started.get()) {
                            throw new IllegalStateException("no size");
                        }
                        return super.getSize();
                    }
                };
        var before = flags(failing);
        started.set(true);
        assertThatThrownBy(() -> new TerminalSelector(failing).selectOne("Pick", TYPES, 0))
                .isInstanceOf(IllegalStateException.class);
        assertThat(flags(failing)).isEqualTo(before);
    }

    @Test
    void anEmptyListIsRefused() throws Exception {
        assertThatThrownBy(() -> selector("\r").selectOne("Pick", List.of(), 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> selector("\r").selectMany("Pick", List.of(), Set.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static final ShellStyle COLOURED = ShellStyle.of(true, false, StandardCharsets.UTF_8);
    private static final java.util.regex.Pattern SGR = java.util.regex.Pattern.compile("\u001b\\[[0-9;]*m");

    private static String withoutColours(String screen) {
        return SGR.matcher(screen).replaceAll("");
    }

    @Test
    void aColouredListPaintsEachPart() throws Exception {
        List<SelectorOption> roles =
                List.of(new SelectorOption("customer", "buys"), new SelectorOption("manager", "runs the shop"));
        new TerminalSelector(terminal("\r"), COLOURED).selectMany("Roles", roles, Set.of(0));

        assertThat(printed())
                .contains("\u001b[1m? Roles")
                .contains("\u001b[36;1m❯ ")
                // green, the bold of the pointer before it turned off in the same sequence
                .containsPattern("\u001b\\[32(;22)?m\\[x]")
                .contains("\u001b[90mbuys")
                .contains("\u001b[90m↑↓ move · Space check · Enter confirm")
                .contains("\u001b[36;1mcustomer");
        assertThat(withoutColours(printed())).contains("? Roles: customer");
    }

    @Test
    void theAnswerOfAColouredListIsCyanAndBold() throws Exception {
        new TerminalSelector(terminal("\033[B\r"), COLOURED).selectOne("Application type", TYPES, 0);

        assertThat(printed()).contains("\u001b[36;1mWeb application with a server");
        assertThat(withoutColours(printed())).contains("? Application type: Web application with a server");
    }

    // the width of a label is that of its visible text: the explanations stay in the column of a plain list
    @Test
    void aColouredListShowsTheSameTextAsAPlainOne() throws Exception {
        // the first drawing only (a redrawing writes again what changed, styles included), and Enter typed once the
        // list is shown: a key typed ahead would be echoed in one run and not the other
        new TerminalSelector(typedAfterTheList("Application type", "\r")).selectOne("Application type", TYPES, 1);
        String plain = printed();
        output.reset();

        new TerminalSelector(typedAfterTheList("Application type", "\r"), COLOURED)
                .selectOne("Application type", TYPES, 1);

        assertThat(withoutColours(printed())).isEqualTo(plain);
    }

    @Test
    void aPlainListWritesNoColour() throws Exception {
        new TerminalSelector(terminal("\033[B\r")).selectOne("Application type", TYPES, 0);

        assertThat(SGR.matcher(printed()).find()).isFalse();
    }

    @Test
    void aPercentOrAnEscapeInALabelIsWrittenAsItIs() throws Exception {
        List<SelectorOption> odd = List.of(new SelectorOption("100%d", "50% off"), new SelectorOption("b", "x"));

        new TerminalSelector(terminal("\r"), COLOURED).selectOne("Pick 100%s", odd, 0);

        assertThat(withoutColours(printed()))
                .contains("? Pick 100%s")
                .contains("50% off")
                .contains("? Pick 100%s: 100%d");
    }

    @Test
    void aCancelledColouredListLeavesTheTerminalWithoutColour() throws Exception {
        Terminal cancelled = typedAfterTheList("Application type", "\003\r");

        assertThatThrownBy(() -> new TerminalSelector(cancelled, COLOURED).selectOne("Application type", TYPES, 0))
                .isInstanceOf(CommandCancelledException.class);

        List<String> sequences = SGR.matcher(printed())
                .results()
                .map(java.util.regex.MatchResult::group)
                .toList();
        assertThat(sequences).last().isEqualTo("\u001b[0m");
    }
}
