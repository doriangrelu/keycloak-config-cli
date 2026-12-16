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

import io.github.doriangrelu.keycloak.config.application.definition.Choice;
import io.github.doriangrelu.keycloak.config.application.definition.CreateRealm;
import io.github.doriangrelu.keycloak.config.application.definition.CreatedRealm;
import io.github.doriangrelu.keycloak.config.application.definition.FormatRealm;
import io.github.doriangrelu.keycloak.config.application.definition.InvalidRealmFolderException;
import io.github.doriangrelu.keycloak.config.application.definition.ReadRealms;
import io.github.doriangrelu.keycloak.config.application.definition.RealmCheck;
import io.github.doriangrelu.keycloak.config.application.definition.RealmFolderExistsException;
import io.github.doriangrelu.keycloak.config.application.definition.RealmSettings;
import io.github.doriangrelu.keycloak.config.application.definition.ReorganizeRealm;
import io.github.doriangrelu.keycloak.config.application.definition.ShowElement;
import io.github.doriangrelu.keycloak.config.application.definition.UnknownFormatException;
import io.github.doriangrelu.keycloak.config.application.definition.port.Questions;
import io.github.doriangrelu.keycloak.config.domain.definition.ClientDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.Defined;
import io.github.doriangrelu.keycloak.config.domain.definition.DefinitionFormat;
import io.github.doriangrelu.keycloak.config.domain.definition.GroupDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.RealmDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.ReorganizationPlan;
import io.github.doriangrelu.keycloak.config.domain.definition.RoleDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import io.github.doriangrelu.keycloak.config.domain.definition.UnreadableFile;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Finding;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.StringJoiner;
import java.util.stream.Collectors;
import org.springframework.shell.core.command.CommandContext;
import org.springframework.shell.core.command.annotation.Argument;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;

/** Lists, opens and shows the realms of the root (ADR-008). */
public class RealmCommands {

    private final ReadRealms readRealms;
    private final FormatRealm formatRealm;
    private final CreateRealm createRealm;
    private final ReorganizeRealm reorganizeRealm;
    private final ShowElement showElement;
    private final ShellSession session;

    public RealmCommands(
            final ReadRealms readRealms,
            final FormatRealm formatRealm,
            final CreateRealm createRealm,
            final ReorganizeRealm reorganizeRealm,
            final ShowElement showElement,
            final ShellSession session) {
        this.showElement = Objects.requireNonNull(showElement, "showElement");
        this.reorganizeRealm = Objects.requireNonNull(reorganizeRealm, "reorganizeRealm");
        this.readRealms = Objects.requireNonNull(readRealms, "readRealms");
        this.formatRealm = Objects.requireNonNull(formatRealm, "formatRealm");
        this.createRealm = Objects.requireNonNull(createRealm, "createRealm");
        this.session = Objects.requireNonNull(session, "session");
    }

    @Command(
            name = {"realm", "create"},
            group = "Realms",
            description =
                    "Create a realm folder with its realm file, and open it: what the options do not give is asked")
    public String create(
            final CommandContext context,
            @Option(longName = "folder", description = "the folder of the realm", required = false)
                    final String folderOption,
            @Option(longName = "realm", description = "the name of the realm, placeholders allowed", required = false)
                    final String realmOption,
            @Option(longName = "format", description = "yaml or json", required = false) final String formatOption) {
        // A root that takes no new realm folder is refused before the first question
        this.createRealm.checkRoot();
        Questions questions = new ConsoleQuestions(context.inputReader(), context.outputWriter(), this.session.style());
        Optional<DefinitionFormat> format = given(formatOption).map(RealmCommands::formatOf);
        String folder = folderOf(folderOption, questions, context.outputWriter());
        TemplatedValue realm = given(realmOption)
                .map(TemplatedValue::of)
                .orElseGet(() -> questions.askValue("Name of the realm", Optional.of(TemplatedValue.of(folder))));
        DefinitionFormat chosen = format.orElseGet(() -> questions.choose(
                "Format of the files",
                List.of(
                        new Choice<>(DefinitionFormat.YAML, "YAML", "readable, accepts comments"),
                        new Choice<>(DefinitionFormat.JSON, "JSON", "no comment")),
                Optional.empty()));
        CreatedRealm created = this.createRealm.create(folder, realm, chosen);
        this.session.open(folder);
        ShellStyle style = this.session.style();
        String message = success(style, "Realm '", folder, "' created: %s/%s".formatted(folder, created.realmFile()));
        return created.rolesFile()
                .map(roles -> message + "\nThe realm roles are declared in " + roles
                        + ": an import deletes the realm roles the files do not declare.")
                .orElse(message);
    }

    /** A success line: the symbol and the text in the colour of success, the name of the element standing out. */
    private static String success(final ShellStyle style, final String before, final String name, final String after) {
        return style.paint(Tone.SUCCESS, style.ok() + " " + before)
                + style.paint(Tone.NAME, name)
                + style.paint(Tone.SUCCESS, after);
    }

    private String folderOf(final String option, final Questions questions, final PrintWriter writer) {
        Optional<String> given = given(option);
        if (given.isPresent()) {
            this.createRealm.checkFolder(given.get());
            return given.get();
        }
        while (true) {
            String answer = questions.ask("Folder of the realm", Optional.empty());
            try {
                this.createRealm.checkFolder(answer);
                return answer;
            } catch (InvalidRealmFolderException | RealmFolderExistsException e) {
                writer.println("  " + e.getMessage());
            }
        }
    }

    private static Optional<String> given(final String option) {
        return Optional.ofNullable(option).map(String::strip).filter(value -> !value.isEmpty());
    }

    /** @throws UnknownFormatException when the format is neither yaml nor json */
    static DefinitionFormat formatOf(final String format) {
        return switch (format.toLowerCase(Locale.ROOT)) {
            case "yaml" -> DefinitionFormat.YAML;
            case "json" -> DefinitionFormat.JSON;
            default -> throw new UnknownFormatException(format);
        };
    }

    @Command(
            name = {"realm", "format"},
            group = "Realms",
            description = "Write the files of the opened realm in the layout of the shell, content unchanged:"
                    + " run it once and commit it apart")
    public String format() {
        List<String> changed = this.formatRealm.format(this.session.requireOpenedRealm());
        ShellStyle style = this.session.style();
        if (changed.isEmpty()) {
            return style.paint(Tone.MUTED, "Already formatted");
        }
        StringJoiner lines = new StringJoiner(System.lineSeparator());
        changed.forEach(file -> lines.add(style.paint(Tone.SUCCESS, style.ok() + " Formatted: " + file)));
        return lines.toString();
    }

    @Command(
            name = {"realm", "reorganize"},
            group = "Realms",
            description = "Move the elements of the opened realm to the standard files (00-realm, 20-clients,"
                    + " 30-roles, 40-groups, 50-links): the plan is shown, then asked unless --apply is given")
    public String reorganize(
            final CommandContext context,
            @Option(
                            longName = "apply",
                            description = "write the moves without asking",
                            required = false,
                            defaultValue = "false")
                    final boolean apply) {
        String folder = this.session.requireOpenedRealm();
        ReorganizationPlan plan = this.reorganizeRealm.plan(folder);
        ShellStyle style = this.session.style();
        if (plan.isEmpty()) {
            List<String> lines = new ArrayList<>();
            lines.add(style.paint(Tone.MUTED, "Nothing to move"));
            lines.addAll(kept(plan));
            return String.join(System.lineSeparator(), lines);
        }
        PrintWriter writer = context.outputWriter();
        describe(style, plan).forEach(writer::println);
        writer.flush();
        boolean confirmed = apply
                || new ConsoleQuestions(context.inputReader(), writer, this.session.style())
                        .confirm("Apply these moves?", false);
        if (!confirmed) {
            return style.paint(Tone.MUTED, "Nothing written: run again with --apply");
        }
        List<String> written = this.reorganizeRealm.apply(folder, plan);
        return success(
                style,
                "Realm '",
                folder,
                "' reorganized: %d files written, %d removed"
                        .formatted(written.size(), plan.removals().size()));
    }

    /** The files of an environment, which the reorganization leaves where they are. */
    private static List<String> kept(final ReorganizationPlan plan) {
        return plan.kept().stream()
                .map(file -> "Kept for its environment: %s".formatted(file))
                .toList();
    }

    private static List<String> describe(final ShellStyle style, final ReorganizationPlan plan) {
        List<String> lines = new ArrayList<>();
        lines.add(style.paint(Tone.TITLE, "Moves planned:"));
        for (ReorganizationPlan.Move move : plan.moves()) {
            String count = move.count().isPresent() ? " (" + move.count().getAsInt() + ")" : "";
            lines.add("  %s%s  %s -> %s".formatted(move.key(), count, move.from(), move.to()));
        }
        for (ReorganizationPlan.Rename rename : plan.renames()) {
            lines.add("  %s -> %s (what is left)".formatted(rename.from(), rename.to()));
        }
        for (String removal : plan.removals()) {
            lines.add("  %s removed".formatted(removal));
        }
        lines.addAll(kept(plan));
        lines.add(style.paint(
                Tone.WARNING,
                style.warn()
                        + " Comments around moved elements may be lost. Commit your files first, then run a dry run"
                        + " after."));
        return lines;
    }

    @Command(
            name = {"realm", "list"},
            group = "Realms",
            description = "List the realm folders of the root")
    public String list() {
        List<String> folders = this.readRealms.list();
        ShellStyle style = this.session.style();
        if (folders.isEmpty()) {
            return style.paint(Tone.MUTED, "No realm folder under the root");
        }
        return folders.stream()
                .map(folder -> style.paint(Tone.NAME, folder))
                .collect(Collectors.joining(System.lineSeparator()));
    }

    @Command(
            name = {"realm", "open"},
            group = "Realms",
            description = "Open a realm: the next commands work on it")
    public String open(@Argument(index = 0, description = "the folder of the realm") final String folderArgument) {
        RealmDefinition realm = this.readRealms.open(folderArgument);
        // "." designates the root folder: the realm is known by the name of its folder
        String folder = realm.folder();
        this.session.open(folder);
        ShellStyle style = this.session.style();
        StringJoiner lines = new StringJoiner(System.lineSeparator());
        lines.add(success(
                style,
                "Realm '",
                folder,
                "' opened (%d clients, %d roles, %d groups)"
                        .formatted(
                                realm.clients().size(),
                                realm.roles().size(),
                                realm.groups().size())));
        for (UnreadableFile file : realm.unreadableFiles()) {
            lines.add(warning(
                    style,
                    "%s:%d cannot be read before rendering: %s. The realm is read-only."
                            .formatted(file.file(), file.line(), file.reason())));
        }
        RealmCheck check = this.readRealms.check(folder, text -> lines.add(warning(style, text)));
        DisabledRules.lines(style, check.disabled()).forEach(lines::add);
        findings(style, realm, check).forEach(lines::add);
        return lines.toString();
    }

    private static String warning(final ShellStyle style, final String text) {
        return style.paint(Tone.WARNING, style.warn() + " " + text);
    }

    /** The non-conformities of the elements, in the order of the files, then the ones of the realm. */
    private static List<String> findings(final ShellStyle style, final RealmDefinition realm, final RealmCheck check) {
        Map<Origin, String> identifiers = new LinkedHashMap<>();
        realm.clients()
                .forEach(client -> identifiers.put(
                        client.origin(), client.definition().clientId().raw()));
        realm.roles()
                .forEach(role ->
                        identifiers.put(role.origin(), role.definition().name().raw()));
        realm.groups()
                .forEach(group ->
                        identifiers.put(group.origin(), group.definition().path()));
        List<String> lines = new ArrayList<>();
        for (Map.Entry<Origin, List<Finding>> entry : check.findings().entrySet()) {
            lines.add(FindingLines.element(style, entry.getKey(), identifiers.getOrDefault(entry.getKey(), "")));
            entry.getValue().forEach(finding -> lines.add(FindingLines.finding(style, finding, Optional.empty())));
        }
        if (!check.realmFindings().isEmpty()) {
            lines.add("  " + style.paint(Tone.NAME, "realm"));
            check.realmFindings().forEach(finding -> lines.add(FindingLines.finding(style, finding, Optional.empty())));
        }
        if (!lines.isEmpty()) {
            lines.addFirst(style.paint(Tone.TITLE, "Rule findings:"));
        }
        return lines;
    }

    @Command(
            name = {"realm", "show"},
            group = "Realms",
            description = "Show the elements and the settings of the opened realm")
    public String show(
            @Option(
                            longName = "full",
                            description = "show the lists of objects in full rather than their count",
                            required = false,
                            defaultValue = "false")
                    final boolean full) {
        RealmDefinition realm = this.readRealms.open(this.session.requireOpenedRealm());
        ShellStyle style = this.session.style();
        StringJoiner lines = new StringJoiner(System.lineSeparator());
        lines.add(style.paint(Tone.TITLE, "Clients:"));
        for (Defined<ClientDefinition> client : realm.clients()) {
            lines.add("  "
                    + style.paint(Tone.NAME, client.definition().clientId().raw())
                    + style.paint(
                            Tone.MUTED,
                            " (%s) — %s".formatted(client.definition().applicationType(), where(client.origin()))));
        }
        lines.add(style.paint(Tone.TITLE, "Roles:"));
        for (Defined<RoleDefinition> role : realm.roles()) {
            String owner = role.definition()
                    .clientId()
                    .map(client -> "client " + client.raw())
                    .orElse("realm");
            lines.add("  " + style.paint(Tone.NAME, role.definition().name().raw())
                    + style.paint(Tone.MUTED, " (%s) — %s".formatted(owner, where(role.origin()))));
        }
        lines.add(style.paint(Tone.TITLE, "Groups:"));
        for (Defined<GroupDefinition> group : realm.groups()) {
            lines.add("  " + style.paint(Tone.NAME, group.definition().path())
                    + style.paint(Tone.MUTED, " — " + where(group.origin())));
        }
        settings(lines, style, this.showElement.realm(realm.folder()), full);
        return lines.toString();
    }

    /** {@code Settings:}, then the findings of the rules of the realm; an empty section is left out. */
    private static void settings(
            final StringJoiner lines, final ShellStyle style, final RealmSettings realm, final boolean full) {
        if (!realm.settings().isEmpty()) {
            lines.add(style.paint(Tone.TITLE, "Settings:"));
            int width = realm.settings().stream()
                    .mapToInt(setting -> DetailLines.key(setting.key()).length())
                    .max()
                    .orElse(0);
            for (RealmSettings.Setting setting : realm.settings()) {
                String key = DetailLines.key(setting.key());
                String files = realm.varies(setting.key())
                        ? style.paint(Tone.MUTED, "  (" + String.join(", ", setting.files()) + ")")
                        : "";
                List<String> value = ValueLines.of(setting.value(), full);
                if (value.size() == 1) {
                    lines.add("  " + key + " ".repeat(width - key.length()) + "  " + value.getFirst() + files);
                } else {
                    lines.add("  " + key + files);
                    value.forEach(line -> lines.add("    " + line));
                }
            }
        }
        if (!realm.findings().isEmpty() || !realm.unverifiable().isEmpty()) {
            lines.add(style.paint(Tone.TITLE, "Rule findings:"));
            realm.findings().forEach(finding -> lines.add(FindingLines.finding(style, finding, Optional.empty())));
            if (!realm.unverifiable().isEmpty()) {
                lines.add("      "
                        + style.paint(
                                Tone.MUTED,
                                "Not checked (placeholders): "
                                        + realm.unverifiable().stream()
                                                .map(Finding::ruleId)
                                                .distinct()
                                                .collect(Collectors.joining(", "))));
            }
        }
    }

    private static String where(final Origin origin) {
        return origin.file() + ":" + origin.line();
    }
}
