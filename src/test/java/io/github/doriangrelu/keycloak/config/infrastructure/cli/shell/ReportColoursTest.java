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
import java.util.List;
import org.junit.jupiter.api.Test;

class ReportColoursTest {

    private static final ShellStyle COLOURED = ShellStyle.of(true, false, StandardCharsets.UTF_8);
    private static final ShellStyle PLAIN = ShellStyle.plain();
    private static final String NL = System.lineSeparator();

    private static String painted(final Tone tone, final String text) {
        return COLOURED.paint(tone, text);
    }

    private static String lines(final String... lines) {
        return String.join(NL, lines) + NL;
    }

    @Test
    void dryRunColoursEachLineByItsStart() {
        String text = lines(
                "Realm 'demo': 3 change(s)",
                "  + role 'a'",
                "  ~ client 'b' (name)",
                "  - group 'c'",
                "  (not compared: secret of client 'b', Keycloak hides it)",
                "Dry run: 3 change(s) pending.");

        assertThat(ReportColours.dryRun(text, COLOURED))
                .isEqualTo(lines(
                        painted(Tone.TITLE, "Realm 'demo': 3 change(s)"),
                        painted(Tone.SUCCESS, "  + role 'a'"),
                        painted(Tone.WARNING, "  ~ client 'b' (name)"),
                        painted(Tone.ERROR, "  - group 'c'"),
                        painted(Tone.MUTED, "  (not compared: secret of client 'b', Keycloak hides it)"),
                        painted(Tone.TITLE, "Dry run: 3 change(s) pending.")));
    }

    @Test
    void dryRunLeavesAnotherLineAsIs() {
        assertThat(ReportColours.dryRun("something else", COLOURED)).isEqualTo("something else");
    }

    @Test
    void dryRunInPlainStyleIsTheSameText() {
        String text = lines("Realm 'demo': 1 change(s)", "  + role 'a'", "Dry run: 1 change(s) pending.");

        assertThat(ReportColours.dryRun(text, PLAIN)).isEqualTo(text);
    }

    @Test
    void onlyTheStartOfALineTellsItsColour() {
        String line = "  ~ client 'x  + y  - z'";

        assertThat(ReportColours.dryRun(line, COLOURED)).isEqualTo(painted(Tone.WARNING, line));
    }

    @Test
    void diffColoursTheSectionsAndTheirItems() {
        List<String> lines = List.of(
                "client 'a' on local, compared with the files of 'demo':",
                "In Keycloak, not in the files:",
                "  extra",
                "In the files, not in Keycloak:",
                "  missing",
                "Different:",
                "  name: 'x' in the files, 'y' in Keycloak",
                "Not compared:",
                "  secret (Keycloak hides it)");

        assertThat(ReportColours.diff(lines, COLOURED))
                .isEqualTo(String.join(
                        NL,
                        painted(Tone.TITLE, lines.get(0)),
                        painted(Tone.ERROR, lines.get(1)),
                        painted(Tone.ERROR, lines.get(2)),
                        painted(Tone.SUCCESS, lines.get(3)),
                        painted(Tone.SUCCESS, lines.get(4)),
                        painted(Tone.WARNING, lines.get(5)),
                        painted(Tone.WARNING, lines.get(6)),
                        painted(Tone.MUTED, lines.get(7)),
                        painted(Tone.MUTED, lines.get(8))));
    }

    @Test
    void noDifferenceHasTheSuccessSymbol() {
        List<String> lines = List.of("realm 'demo' on local, compared with the files of 'demo':", "No difference");

        assertThat(ReportColours.diff(lines, PLAIN)).isEqualTo(lines.get(0) + NL + "\u2714 No difference");
        assertThat(ReportColours.diff(lines, COLOURED))
                .isEqualTo(painted(Tone.TITLE, lines.get(0)) + NL + painted(Tone.SUCCESS, "\u2714 No difference"));
    }

    @Test
    void diffInPlainStyleKeepsEveryOtherLine() {
        List<String> lines = List.of("header:", "Different:", "  a");

        assertThat(ReportColours.diff(lines, PLAIN)).isEqualTo(String.join(NL, lines));
    }

    @Test
    void theHeaderIsATitleTheSkippedLineAndNothingToImportAreMuted() {
        assertThat(ReportColours.header("Dry run of 'demo' on local (http://x)", COLOURED))
                .isEqualTo(painted(Tone.TITLE, "Dry run of 'demo' on local (http://x)"));
        assertThat(ReportColours.skipped("Skipped for environment dev: a.json", COLOURED))
                .isEqualTo(painted(Tone.MUTED, "Skipped for environment dev: a.json"));
        assertThat(ReportColours.nothingToImport(COLOURED)).isEqualTo(painted(Tone.MUTED, "Nothing to import"));
    }

    @Test
    void theHeaderTheSkippedLineAndNothingToImportAreUnchangedInPlainStyle() {
        assertThat(ReportColours.header("Import of 'demo'", PLAIN)).isEqualTo("Import of 'demo'");
        assertThat(ReportColours.skipped("Skipped for environment dev", PLAIN))
                .isEqualTo("Skipped for environment dev");
        assertThat(ReportColours.nothingToImport(PLAIN)).isEqualTo("Nothing to import");
    }
}
