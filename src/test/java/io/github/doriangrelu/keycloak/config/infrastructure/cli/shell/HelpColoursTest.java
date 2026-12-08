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

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class HelpColoursTest {

    private static final ShellStyle COLOURED = ShellStyle.of(true, false, StandardCharsets.UTF_8);
    private static final ShellStyle PLAIN = ShellStyle.plain();
    private static final String NL = System.lineSeparator();

    /** The list of the commands, as Spring Shell writes it. */
    private static final String COMMANDS = String.join(
            NL,
            "AVAILABLE COMMANDS",
            "",
            "Built-In Commands",
            "\tquit, exit: Exit the shell",
            "Realms",
            "\trealm open: Open a realm: the next commands work on it",
            "");

    /** The help of a command, as Spring Shell writes it. */
    private static final String COMMAND = String.join(
            "\n",
            "NAME",
            "\trealm import - Import the opened realm: the changes are shown",
            "",
            "SYNOPSIS",
            "\trealm import [--var String] [--apply boolean] --help",
            "",
            "OPTIONS",
            "\t--var String",
            "\tthe value of a variable, name=value",
            "\t[Optional, default = ]",
            "",
            "\t--folder String",
            "\tthe folder",
            "\t[Mandatory]",
            "",
            "\t--help or -h",
            "\thelp for realm import",
            "\t[Optional]",
            "",
            "");

    @Test
    void aDescriptionIsWrittenAsItIsEvenWhenItStartsLikeAnOption() {
        String help = String.join("\n", "DESCRIPTION", "\t- deletes nothing", "\t[beta] for tests", "");

        assertThat(HelpColours.command(help, COLOURED))
                .contains("\t- deletes nothing")
                .contains("\t[beta] for tests");
    }

    private static String painted(final Tone tone, final String text) {
        return COLOURED.paint(tone, text);
    }

    @Test
    void withoutColoursTheTextOfSpringShellIsKept() {
        assertThat(HelpColours.commands(COMMANDS, PLAIN)).isEqualTo(COMMANDS);
        assertThat(HelpColours.command(COMMAND, PLAIN)).isEqualTo(COMMAND);
    }

    @Test
    void theListShowsItsTitleAndGroupsInBoldAndTheNamesOfTheCommands() {
        String shown = HelpColours.commands(COMMANDS, COLOURED);

        assertThat(shown)
                .contains(painted(Tone.TITLE, "AVAILABLE COMMANDS"))
                .contains(painted(Tone.TITLE, "Built-In Commands"))
                .contains("\t" + painted(Tone.NAME, "quit, exit") + ": Exit the shell")
                .contains("\t" + painted(Tone.NAME, "realm open") + ": Open a realm: the next commands work on it");
    }

    @Test
    void eachGroupOfTheListFollowsABlankLine() {
        String shown = HelpColours.commands(COMMANDS, COLOURED);

        assertThat(shown)
                .contains(
                        painted(Tone.TITLE, "AVAILABLE COMMANDS") + NL + NL + painted(Tone.TITLE, "Built-In Commands"))
                .contains(": Exit the shell" + NL + NL + painted(Tone.TITLE, "Realms"));
    }

    @Test
    void theHelpOfACommandShowsItsSectionsNameAndOptions() {
        String shown = HelpColours.command(COMMAND, COLOURED);

        assertThat(shown)
                .contains(painted(Tone.TITLE, "NAME"))
                .contains(painted(Tone.TITLE, "OPTIONS"))
                .contains(
                        "\t" + painted(Tone.NAME, "realm import") + " - Import the opened realm: the changes are shown")
                .contains("\t" + painted(Tone.NAME, "--var") + " " + painted(Tone.MUTED, "String"))
                .contains("\t" + painted(Tone.NAME, "--help") + " or " + painted(Tone.NAME, "-h"))
                .contains("\tthe value of a variable, name=value")
                .contains("\t" + painted(Tone.MUTED, "[Optional, default = ]"))
                .contains("\t" + painted(Tone.WARNING, "[Mandatory]"));
    }
}
