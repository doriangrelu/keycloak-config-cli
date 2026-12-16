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

import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Finding;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Severity;
import java.util.Locale;
import java.util.Optional;

/** The lines of the rule findings, shared by the commands that show them: {@code realm open}, the {@code show}. */
final class FindingLines {

    private FindingLines() {}

    /** The line before the findings of an element: its position, then its identifier. */
    static String element(final ShellStyle style, final Origin origin, final String identifier) {
        return "  " + style.paint(Tone.MUTED, origin.file() + ":" + origin.line()) + " "
                + style.paint(Tone.NAME, identifier);
    }

    /**
     * A finding, {@code    [<severity>] <rule>: <message>}, red when required.
     *
     * @param mark what follows the message in parentheses, empty for nothing
     */
    static String finding(final ShellStyle style, final Finding finding, final Optional<String> mark) {
        Tone tone = finding.severity() == Severity.REQUIRED ? Tone.ERROR : Tone.WARNING;
        return style.paint(
                tone,
                "    [%s] %s: %s%s"
                        .formatted(
                                finding.severity().name().toLowerCase(Locale.ROOT),
                                finding.ruleId(),
                                finding.message(),
                                mark.map(text -> " (" + text + ")").orElse("")));
    }
}
