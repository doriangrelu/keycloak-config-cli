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

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.shell.core.command.Command;
import org.springframework.shell.core.command.CommandArgument;
import org.springframework.shell.core.command.CommandContext;
import org.springframework.shell.core.command.CommandRegistry;
import org.springframework.shell.core.command.Help;
import org.springframework.shell.core.command.ParsedInput;

class ShellHelpTest {

    private static final ShellStyle COLOURED = ShellStyle.of(true, false, StandardCharsets.UTF_8);

    private final ShellSession session = new ShellSession();
    private final ShellHelp help = new ShellHelp(this.session);
    private final CommandRegistry registry = new CommandRegistry(Set.of(this.help));

    private String run(final Command command, final String... words) throws Exception {
        List<CommandArgument> arguments = new java.util.ArrayList<>();
        for (int i = 0; i < words.length; i++) {
            arguments.add(new CommandArgument(i, null, null, words[i], String.class, false));
        }
        StringWriter output = new StringWriter();
        command.execute(new CommandContext(
                new ParsedInput("help", List.of(), List.of(), arguments),
                this.registry,
                new PrintWriter(output),
                null));
        return output.toString();
    }

    @Test
    void itIsTheHelpCommandOfSpringShell() {
        Help builtIn = new Help();

        assertThat(this.help.getName()).isEqualTo(builtIn.getName());
        assertThat(this.help.getGroup()).isEqualTo(builtIn.getGroup());
        assertThat(this.help.getDescription()).isEqualTo(builtIn.getDescription());
    }

    @Test
    void withoutColoursItWritesWhatSpringShellWrites() throws Exception {
        assertThat(run(this.help)).isEqualTo(run(new Help()));
        assertThat(run(this.help, "help")).isEqualTo(run(new Help(), "help"));
    }

    @Test
    void inAColouredSessionTheListIsColoured() throws Exception {
        this.session.useStyle(COLOURED);

        assertThat(run(this.help))
                .contains(COLOURED.paint(Tone.TITLE, "AVAILABLE COMMANDS"))
                .contains(COLOURED.paint(Tone.NAME, "help") + ": Show help about available commands");
    }

    @Test
    void inAColouredSessionTheHelpOfACommandIsColoured() throws Exception {
        this.session.useStyle(COLOURED);

        assertThat(run(this.help, "help"))
                .contains(COLOURED.paint(Tone.TITLE, "NAME"))
                .contains(COLOURED.paint(Tone.NAME, "help") + " - Show help about available commands");
    }
}
