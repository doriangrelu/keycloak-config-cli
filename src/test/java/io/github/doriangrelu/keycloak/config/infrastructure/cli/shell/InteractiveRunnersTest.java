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

    private InteractiveRunners runners(ShellTerminal terminal) {
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("runner", this.springShellRunner);
        return new InteractiveRunners(
                () -> terminal,
                beans.getBeanProvider(ShellRunner.class),
                new ShellPrompt(new ShellSession()),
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
        InteractiveRunners runners = runners(xterm("abandon\rhello\r"));

        runners.open().run(new String[0]);
        runners.close();

        assertThat(printed()).contains("Unable to run command abandon : Command cancelled.");
        assertThat(next).isTrue();
    }
}
