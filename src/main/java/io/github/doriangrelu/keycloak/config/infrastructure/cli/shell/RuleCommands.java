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

import io.github.doriangrelu.keycloak.config.application.definition.CheckRealm;
import io.github.doriangrelu.keycloak.config.application.definition.Choice;
import io.github.doriangrelu.keycloak.config.application.definition.ElementExamination;
import io.github.doriangrelu.keycloak.config.application.definition.FixFilter;
import io.github.doriangrelu.keycloak.config.application.definition.FixPlan;
import io.github.doriangrelu.keycloak.config.application.definition.FixRealm;
import io.github.doriangrelu.keycloak.config.application.definition.FixResult;
import io.github.doriangrelu.keycloak.config.application.definition.PlannedFix;
import io.github.doriangrelu.keycloak.config.application.definition.RealmExamination;
import io.github.doriangrelu.keycloak.config.application.definition.RuleBook;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Fix;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Outcome;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Rule;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.RuleSet;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.StringJoiner;
import java.util.stream.Stream;
import org.springframework.shell.core.command.CommandContext;
import org.springframework.shell.core.command.CommandOption;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;

/** The rules in force (ADR-009), and what they say about the opened realm (ADR-015). */
public class RuleCommands {

    private static final String RULE = "rule";

    private final RuleBook ruleBook;
    private final ShellSession session;
    private final CheckRealm checkRealm;
    private final FixRealm fixRealm;

    public RuleCommands(
            final RuleBook ruleBook, final ShellSession session, final CheckRealm checkRealm, final FixRealm fixRealm) {
        this.ruleBook = Objects.requireNonNull(ruleBook, "ruleBook");
        this.session = Objects.requireNonNull(session, "session");
        this.checkRealm = Objects.requireNonNull(checkRealm, "checkRealm");
        this.fixRealm = Objects.requireNonNull(fixRealm, "fixRealm");
    }

    @Command(
            name = {"rules", "list"},
            group = "Rules",
            description = "List the rules in force, and the ones the organisation switched off with their reason")
    public String list() {
        RuleSet rules = this.ruleBook.rules();
        ShellStyle style = this.session.style();
        StringJoiner lines = new StringJoiner(System.lineSeparator());
        for (Rule rule : rules.rules()) {
            lines.add(style.paint(Tone.NAME, rule.id())
                    + style.paint(
                            Tone.MUTED,
                            "  %s  %s  %s"
                                    .formatted(
                                            rule.element().name().toLowerCase(Locale.ROOT),
                                            rule.severity().name().toLowerCase(Locale.ROOT),
                                            rule.message())));
        }
        DisabledRules.lines(style, rules.disablements()).forEach(lines::add);
        return lines.toString();
    }

    /**
     * Reads the files only, even of a read-only realm, and writes nothing: the findings, even required ones, do not make
     * the command fail.
     */
    @Command(
            name = {"rules", "check"},
            group = "Rules",
            description = "Show every rule finding of the opened realm, each one fixable or by hand")
    public String check() {
        String folder = this.session.requireOpenedRealm();
        ShellStyle style = this.session.style();
        List<String> lines = new ArrayList<>();
        RealmExamination examination =
                this.checkRealm.check(folder, text -> lines.add(style.paint(Tone.WARNING, style.warn() + " " + text)));
        lines.addAll(DisabledRules.lines(style, examination.disabled()));
        if (examination.failures() > 0) {
            lines.add(style.paint(Tone.TITLE, "Rule findings:"));
            if (hasFailure(examination.realm())) {
                lines.add("  " + style.paint(Tone.NAME, "realm"));
                failures(style, examination.realm(), lines);
            }
            for (ElementExamination element : examination.elements()) {
                if (hasFailure(element.fixes())) {
                    lines.add(FindingLines.element(style, element.origin(), element.identifier()));
                    failures(style, element.fixes(), lines);
                }
            }
        }
        unchecked(style, examination, lines);
        if (examination.failures() == 0) {
            lines.add(style.paint(Tone.MUTED, "No rule finding"));
        } else {
            int fixable = examination.fixable();
            lines.add("%d %s: %d fixable, %d by hand"
                    .formatted(
                            examination.failures(),
                            examination.failures() == 1 ? "finding" : "findings",
                            fixable,
                            examination.failures() - fixable));
        }
        return String.join(System.lineSeparator(), lines);
    }

    /**
     * The fixes are shown, then chosen in a list where all are checked; with {@code --apply}, or nothing to answer them
     * (a script), they are not asked: {@code --apply} writes them all, without it nothing is written. The findings to fix
     * by hand follow; once written, the rules are checked again.
     */
    @Command(
            name = {"rules", "fix"},
            group = "Rules",
            description =
                    "Fix the rule findings of the opened realm: the fixes are shown, then chosen unless --apply is"
                            + " given")
    public String fix(
            final CommandContext context,
            @Option(
                            longName = "severity",
                            description = "only the fixes of this severity: required or advice",
                            required = false)
                    final String severity,
            @Option(
                            longName = RULE,
                            description = "only the fixes of this rule; repeat it or separate the rules with commas",
                            required = false)
                    final String[] rules,
            @Option(
                            longName = "apply",
                            description = "write every fix without asking",
                            required = false,
                            defaultValue = "false")
                    final boolean apply) {
        String folder = this.session.requireOpenedRealm();
        ShellStyle style = this.session.style();
        PrintWriter writer = context.outputWriter();
        FixFilter filter = new FixFilter(
                severity == null ? Optional.empty() : Optional.of(FixFilter.severityOf(severity)),
                ruleIds(context, rules));
        FixPlan plan = this.fixRealm.plan(
                folder, filter, text -> writer.println(style.paint(Tone.WARNING, style.warn() + " " + text)));
        if (plan.fixes().isEmpty()) {
            List<String> lines = new ArrayList<>();
            lines.add(style.paint(Tone.MUTED, "Nothing to fix"));
            lines.addAll(FixLines.byHand(style, plan.byHand()));
            return String.join(System.lineSeparator(), lines);
        }
        ConsoleQuestions questions = new ConsoleQuestions(context.inputReader(), writer, style);
        List<PlannedFix> chosen;
        if (apply || !questions.canAnswer()) {
            FixLines.plan(style, plan.fixes()).forEach(writer::println);
            FixLines.byHand(style, plan.byHand()).forEach(writer::println);
            writer.flush();
            if (!apply) {
                return style.paint(Tone.MUTED, "Nothing written: run again with --apply");
            }
            chosen = plan.fixes();
        } else {
            List<String> labels = FixLines.labels(plan.fixes());
            List<Choice<PlannedFix>> choices = new ArrayList<>();
            for (int i = 0; i < plan.fixes().size(); i++) {
                choices.add(new Choice<>(plan.fixes().get(i), labels.get(i), ""));
            }
            chosen = questions.chooseMany("Fixes to apply", choices, plan.fixes());
            FixLines.byHand(style, plan.byHand()).forEach(writer::println);
            writer.flush();
        }
        if (chosen.isEmpty()) {
            return style.paint(Tone.MUTED, "Nothing written");
        }
        FixResult result = this.fixRealm.apply(folder, chosen);
        return String.join(System.lineSeparator(), FixLines.result(style, result));
    }

    /** The rules of every {@code --rule}, each one possibly holding several rules separated by commas. */
    private static Set<String> ruleIds(final CommandContext context, final String[] rules) {
        // the parsed options carry a repeated --rule, the bound array the comma form
        Stream<String> given = context.parsedInput().options().stream()
                .filter(option -> RULE.equals(option.longName()))
                .map(CommandOption::value);
        Stream<String> bound = rules == null ? Stream.empty() : Arrays.stream(rules);
        Set<String> ids = new LinkedHashSet<>();
        Stream.concat(given, bound)
                .filter(Objects::nonNull)
                .flatMap(value -> Arrays.stream(value.split(",")))
                .map(String::strip)
                .filter(id -> !id.isEmpty())
                .forEach(ids::add);
        return ids;
    }

    private static boolean hasFailure(final List<Fix> fixes) {
        return fixes.stream().anyMatch(fix -> fix.finding().outcome() == Outcome.FAILED);
    }

    /** The failures, required before advice as the examination gives them, each marked fixable or by hand. */
    private static void failures(final ShellStyle style, final List<Fix> fixes, final List<String> lines) {
        fixes.stream()
                .filter(fix -> fix.finding().outcome() == Outcome.FAILED)
                .forEach(fix -> lines.add(FindingLines.finding(
                        style, fix.finding(), Optional.of(fix.fixable() ? "fixable" : "by hand"))));
    }

    /** {@code Not checked (placeholders):}, a line per rule a placeholder keeps from checking; nothing when none. */
    private static void unchecked(
            final ShellStyle style, final RealmExamination examination, final List<String> lines) {
        List<String> unchecked = new ArrayList<>();
        unverifiable(examination.realm())
                .forEach(ruleId -> unchecked.add("  realm" + style.paint(Tone.MUTED, "  " + ruleId)));
        for (ElementExamination element : examination.elements()) {
            String where = "  %s:%d %s"
                    .formatted(element.origin().file(), element.origin().line(), element.identifier());
            unverifiable(element.fixes())
                    .forEach(ruleId -> unchecked.add(where + style.paint(Tone.MUTED, "  " + ruleId)));
        }
        if (!unchecked.isEmpty()) {
            lines.add(style.paint(Tone.TITLE, "Not checked (placeholders):"));
            lines.addAll(unchecked);
        }
    }

    private static List<String> unverifiable(final List<Fix> fixes) {
        return fixes.stream()
                .filter(fix -> fix.finding().outcome() == Outcome.UNVERIFIABLE)
                .map(fix -> fix.finding().ruleId())
                .toList();
    }
}
