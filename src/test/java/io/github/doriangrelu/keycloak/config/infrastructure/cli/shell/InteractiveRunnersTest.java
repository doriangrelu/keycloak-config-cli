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

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.jline.terminal.impl.DumbTerminal;
import org.jline.terminal.impl.ExternalTerminal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.shell.core.ShellRunner;
import org.springframework.shell.core.command.Command;
import org.springframework.shell.core.command.CommandContext;
import org.springframework.shell.core.command.CommandRegistry;
import org.springframework.shell.core.command.DefaultCommandParser;

@Timeout(value = 30, unit = TimeUnit.SECONDS)
class InteractiveRunnersTest {

    private final ByteArrayOutputStream output = new ByteArrayOutputStream();
    private final ShellRunner springShellRunner = mock(ShellRunner.class);
    private final CommandRegistry registry = new CommandRegistry();
    private final ShellSession session = new ShellSession();

    private InteractiveRunners runners(ShellTerminal terminal) {
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("runner", this.springShellRunner);
        return new InteractiveRunners(
                () -> terminal,
                beans.getBeanProvider(ShellRunner.class),
                new ShellPrompt(this.session),
                new DefaultCommandParser(this.registry),
                this.registry);
    }

    // Built directly: TerminalBuilder probes providers by starting processes, which hangs where no usable shell exists
    private ShellTerminal xterm(String keys) throws Exception {
        return ShellTerminal.of(new ExternalTerminal(
                "test",
                "xterm-256color",
                new ByteArrayInputStream(keys.getBytes(StandardCharsets.UTF_8)),
                this.output,
                StandardCharsets.UTF_8));
    }

    private String printed() {
        return this.output.toString(StandardCharsets.UTF_8);
    }

    @Test
    void aDumbTerminalKeepsTheRunnerOfSpringShell() throws Exception {
        ShellTerminal dumb =
                ShellTerminal.of(new DumbTerminal(new ByteArrayInputStream(new byte[0]), new ByteArrayOutputStream()));
        InteractiveRunners runners = runners(dumb);

        assertThat(runners.open()).isSameAs(this.springShellRunner);
        runners.close();
    }

    @Test
    void aRealTerminalGivesAJLineRunnerThatSelects() throws Exception {
        InteractiveRunners runners = runners(xterm(""));

        ShellRunner runner = runners.open();

        assertThat(runner).isInstanceOf(TerminalShellRunner.class);
        assertThat(((TerminalShellRunner) runner).getReader()).isInstanceOf(SelectingReader.class);
        runners.close();
    }

    @Test
    void aCancelledCommandIsReportedAndTheNextCommandIsRead() throws Exception {
        AtomicBoolean next = new AtomicBoolean();
        Consumer<CommandContext> abandon = context -> {
            throw new CommandCancelledException();
        };
        Consumer<CommandContext> hello = context -> next.set(true);
        this.registry.registerCommand(Command.builder().name("abandon").execute(abandon));
        this.registry.registerCommand(Command.builder().name("hello").execute(hello));
        this.session.useStyle(COLOURED);
        InteractiveRunners runners = runners(xterm("abandon\rhello\r"));

        runners.open().run(new String[0]);
        runners.close();

        assertThat(printed())
                .contains(GREY + "Command cancelled." + RESET)
                .doesNotContain("Unable to run command")
                .doesNotContain("✖");
        assertThat(next).isTrue();
    }

    private static final ShellStyle COLOURED = ShellStyle.of(true, false, StandardCharsets.UTF_8);
    private static final String RESET = "\u001b[0m";
    private static final String GREY = "\u001b[90m";
    private static final java.util.regex.Pattern SGR = java.util.regex.Pattern.compile("\u001b\\[[0-9;]*m");
    private static final java.util.regex.Pattern ANY_SEQUENCE =
            java.util.regex.Pattern.compile("\u001b\\[[?0-9;]*[a-zA-Z]|\u001b[=>]");

    /** The text of the screen: no escape sequence, and a newline for each end of line. */
    private String screenText() {
        return ANY_SEQUENCE.matcher(printed()).replaceAll("").replace("\r", "");
    }

    private void failing(String name, String message) {
        Consumer<CommandContext> fail = context -> {
            throw new IllegalStateException(message);
        };
        this.registry.registerCommand(Command.builder().name(name).execute(fail));
    }

    @Test
    void aFailedCommandIsShownAsAnErrorInRed() throws Exception {
        failing("fail", "Keycloak at https://keycloak.example.org refused the login");
        this.session.useStyle(COLOURED);
        InteractiveRunners runners = runners(xterm("fail\r"));

        runners.open().run(new String[0]);
        runners.close();

        assertThat(printed())
                .contains("\u001b[31m\u2716 Keycloak at https://keycloak.example.org refused the login" + RESET)
                .doesNotContain("Unable to run command");
    }

    @Test
    void withNoColorAnErrorHasItsSymbolAndNoColour() throws Exception {
        failing("fail", "Keycloak said no");
        this.session.useStyle(ShellStyle.of(true, true, StandardCharsets.UTF_8));
        InteractiveRunners runners = runners(xterm("fail\r"));

        runners.open().run(new String[0]);
        runners.close();

        assertThat(screenText()).contains("\n\u2716 Keycloak said no\n");
        assertThat(SGR.matcher(printed()).find()).isFalse();
    }

    @Test
    void theMessageOfAFailureFollowsTheNameOfTheCommand() {
        ShellStyle plain = ShellStyle.plain();

        assertThat(TerminalShellRunner.shown("Unable to run command client create: Client 'x' exists", plain))
                .isEqualTo("\u2716 Client 'x' exists");
        assertThat(TerminalShellRunner.shown("Unable to run command connect : a: b", plain))
                .isEqualTo("\u2716 a: b");
        assertThat(TerminalShellRunner.shown("Unable to run command connect ", plain))
                .isEqualTo("\u2716 Unable to run command connect ");
        assertThat(TerminalShellRunner.shown("Exiting the shell", plain)).isEqualTo("Exiting the shell");
    }

    @Test
    void anUnknownCommandIsAnErrorFollowedByTheColouredList() {
        assertThat(TerminalShellRunner.shown("Command nope not found", COLOURED))
                .isEqualTo(COLOURED.paint(Tone.ERROR, "✖ Command nope not found"));
        String list = "AVAILABLE COMMANDS" + System.lineSeparator();
        assertThat(TerminalShellRunner.shown(list, COLOURED)).isEqualTo(HelpColours.commands(list, COLOURED));
        assertThat(TerminalShellRunner.shown(list, ShellStyle.plain())).isEqualTo(list);
        // without colours (NO_COLOR), the error keeps its symbol, as the other errors of the session
        assertThat(TerminalShellRunner.shown("Command nope not found", ShellStyle.plain()))
                .isEqualTo(ShellStyle.plain().fail() + " Command nope not found");
    }

    @Test
    void aResultIsSurroundedByBlankLines() throws Exception {
        Consumer<CommandContext> hello = context -> context.outputWriter().println("Hello");
        this.registry.registerCommand(Command.builder().name("hello").execute(hello));
        this.session.useStyle(COLOURED);
        InteractiveRunners runners = runners(xterm("hello\rhello\r"));

        runners.open().run(new String[0]);
        runners.close();

        assertThat(screenText()).contains("kcc> hello\n\nHello\n\nkcc> hello\n\nHello\n\nkcc> ");
    }

    @Test
    void aQuestionRightAfterTheCommandHasASingleBlankLineBeforeIt() throws Exception {
        Consumer<CommandContext> ask = context -> context.outputWriter()
                .println(new ConsoleQuestions(context.inputReader(), context.outputWriter(), this.session.style())
                        .ask("Client id", java.util.Optional.empty()));
        this.registry.registerCommand(Command.builder().name("ask").execute(ask));
        this.session.useStyle(COLOURED);
        InteractiveRunners runners = runners(xterm("ask\rshop\r"));

        runners.open().run(new String[0]);
        runners.close();

        assertThat(screenText()).contains("kcc> ask\n\n? Client id: shop\n\nshop\n\nkcc> ");
    }

    @Test
    void anErrorAfterTheLastAnswerHasABlankLineBeforeIt() throws Exception {
        Consumer<CommandContext> ask = context -> {
            new ConsoleQuestions(context.inputReader(), context.outputWriter(), this.session.style())
                    .ask("Client id", java.util.Optional.empty());
            throw new IllegalStateException("Client 'shop' already exists");
        };
        this.registry.registerCommand(Command.builder().name("ask").execute(ask));
        this.session.useStyle(ShellStyle.of(true, true, StandardCharsets.UTF_8));
        InteractiveRunners runners = runners(xterm("ask\rshop\r"));

        runners.open().run(new String[0]);
        runners.close();

        assertThat(screenText()).contains("kcc> ask\n\n? Client id: shop\n\n✖ Client 'shop' already exists\n\nkcc> ");
    }

    @Test
    void aPlainSessionWritesTheResultRightUnderTheAnswer() throws Exception {
        Consumer<CommandContext> ask = context -> context.outputWriter()
                .println(new ConsoleQuestions(context.inputReader(), context.outputWriter(), this.session.style())
                        .ask("Client id", java.util.Optional.empty()));
        this.registry.registerCommand(Command.builder().name("ask").execute(ask));
        InteractiveRunners runners = runners(xterm("ask\rshop\r"));

        runners.open().run(new String[0]);
        runners.close();

        assertThat(screenText()).contains("kcc> ask\n? Client id: shop\nshop\nkcc> ");
    }

    @Test
    void aPlainSessionIsCompact() throws Exception {
        Consumer<CommandContext> hello = context -> context.outputWriter().println("Hello");
        this.registry.registerCommand(Command.builder().name("hello").execute(hello));
        InteractiveRunners runners = runners(xterm("hello\r"));

        runners.open().run(new String[0]);
        runners.close();

        assertThat(screenText()).contains("kcc> hello\nHello\nkcc> ");
    }
}
