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

import io.github.doriangrelu.keycloak.config.application.definition.ReadRealms;
import io.github.doriangrelu.keycloak.config.application.definition.RuleBook;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.jline.terminal.impl.ExternalTerminal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.shell.core.ShellRunner;
import org.springframework.shell.core.command.CommandRegistry;
import org.springframework.shell.core.command.DefaultCommandParser;

@Timeout(value = 30, unit = TimeUnit.SECONDS)
class ShellLauncherTest {

    @TempDir
    Path folder;

    private final ShellSession session = new ShellSession();

    private ShellLauncher launcher(final ShellProperties properties, final Map<String, String> environment) {
        CommandRegistry registry = new CommandRegistry();
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("runner", mock(ShellRunner.class));
        // Built directly: TerminalBuilder probes providers by starting processes, which hangs on some machines
        ShellTerminal terminal = terminal();
        InteractiveRunners runners = new InteractiveRunners(
                () -> terminal,
                beans.getBeanProvider(ShellRunner.class),
                new ShellPrompt(this.session),
                new DefaultCommandParser(registry),
                registry);
        return new ShellLauncher(
                properties,
                mock(RuleBook.class),
                mock(ReadRealms.class),
                this.session,
                new DefaultCommandParser(registry),
                registry,
                runners,
                new PrintWriter(new ByteArrayOutputStream(), true),
                mock(ConnectionCommands.class),
                environment::get);
    }

    private static ShellTerminal terminal() {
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

    private ShellProperties interactive() {
        return new ShellProperties(this.folder, null, null, null, null, null);
    }

    @Test
    void aScriptLeavesAPlainStyleInTheSession() throws Exception {
        Path script = Files.writeString(this.folder.resolve("run.kcc"), "# nothing");
        ShellProperties properties = new ShellProperties(this.folder, null, null, null, script, null);

        launcher(properties, Map.of()).run(null);

        assertThat(this.session.style().colours()).isFalse();
        assertThat(this.session.style().airy()).isFalse();
    }

    @Test
    void aSingleCommandLeavesAPlainStyleInTheSession() throws Exception {
        ShellProperties properties = new ShellProperties(this.folder, null, "help", null, null, null);

        launcher(properties, Map.of()).run(null);

        assertThat(this.session.style().colours()).isFalse();
        assertThat(this.session.style().airy()).isFalse();
    }

    @Test
    void anInteractiveTerminalGivesAColouredAiryStyle() throws Exception {
        launcher(interactive(), Map.of()).run(null);

        assertThat(this.session.style().colours()).isTrue();
        assertThat(this.session.style().airy()).isTrue();
    }

    @Test
    void noColorKeepsTheAiryStyleWithoutColours() throws Exception {
        launcher(interactive(), Map.of("NO_COLOR", "1")).run(null);

        assertThat(this.session.style().colours()).isFalse();
        assertThat(this.session.style().airy()).isTrue();
    }

    @Test
    void anEmptyNoColorIsIgnored() throws Exception {
        launcher(interactive(), Map.of("NO_COLOR", "")).run(null);

        assertThat(this.session.style().colours()).isTrue();
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "realm dry-run --var shopSecret=s3cr3t | realm dry-run --var shopSecret=***",
                "realm import --var=a=x=y --apply --var b=z | realm import --var=a=*** --apply --var b=***",
                "realm import --var title=\"a b\" --apply | realm import --var title=*** --apply",
                "realm import --var \"title=a b\" --apply | realm import --var \"title=***\" --apply",
                "realm dry-run --var =s3cr3t | realm dry-run --var =***",
                "realm dry-run --var noEqual | realm dry-run --var ***",
                "realm dry-run --var shopSecret:s3cr3t --apply | realm dry-run --var *** --apply",
                "realm dry-run --var=shopSecret:s3cr3t | realm dry-run --var=***",
                "realm dry-run --var \"shopSecret s3cr3t\" | realm dry-run --var ***",
                "realm dry-run --var | realm dry-run --var",
                "realm dry-run --variant x=y | realm dry-run --variant x=y",
                "realm show | realm show"
            })
    void theValuesOfVarAreHidden(final String command, final String shown) {
        assertThat(ShellLauncher.shown(command)).isEqualTo(shown);
    }
}
