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

import io.github.doriangrelu.keycloak.config.application.definition.Connection;
import io.github.doriangrelu.keycloak.config.application.definition.DiffElement;
import io.github.doriangrelu.keycloak.config.application.definition.ResolveVariables;
import io.github.doriangrelu.keycloak.config.application.definition.port.Questions;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ElementDiff;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ElementRef;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import org.springframework.shell.core.command.CommandContext;
import org.springframework.shell.core.command.annotation.Argument;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.shell.core.command.annotation.Option;

/**
 * The comparison of an element of the opened realm with the same element on the connected target (US-008-05): what
 * Keycloak has that the files do not, what the files have that Keycloak does not, what differs, and what is not
 * compared (a secret, or a variable without value). Nothing is written; the values of the variables come from
 * {@code --var}, the session, {@code KCC_VAR_<name>} or the default value of the placeholder, and are never shown.
 */
public class DiffCommands {

    private static final String VAR = "var";
    private static final String VAR_DESCRIPTION = "the value of a variable, name=value; repeat it for each variable";

    private final Function<Questions, DiffElement> diffElement;
    private final ShellSession session;

    /** @param diffElement the use case, built with the questions of the command, which it never asks */
    public DiffCommands(final Function<Questions, DiffElement> diffElement, final ShellSession session) {
        this.diffElement = Objects.requireNonNull(diffElement, "diffElement");
        this.session = Objects.requireNonNull(session, "session");
    }

    @Command(
            name = {"client", "diff"},
            group = "Clients",
            description = "Compare a client of the opened realm with the same client on the connected target,"
                    + " writing nothing")
    public String clientDiff(
            final CommandContext context,
            @Argument(index = 0, description = "the id of the client, as in the files") final String clientId,
            @Option(longName = VAR, description = VAR_DESCRIPTION, required = false) final String var) {
        return compare(context, ElementRef.client(clientId));
    }

    @Command(
            name = {"role", "diff"},
            group = "Roles",
            description = "Compare a role of the opened realm with the same role on the connected target,"
                    + " writing nothing")
    public String roleDiff(
            final CommandContext context,
            @Argument(index = 0, description = "the name of the role") final String name,
            @Option(
                            longName = "client",
                            description = "the id of the client owning the role; none for a realm role",
                            required = false)
                    final String client,
            @Option(longName = VAR, description = VAR_DESCRIPTION, required = false) final String var) {
        boolean ofClient = client != null && !client.isBlank();
        return compare(context, ofClient ? ElementRef.clientRole(client, name) : ElementRef.realmRole(name));
    }

    @Command(
            name = {"group", "diff"},
            group = "Groups",
            description = "Compare a group of the opened realm with the same group on the connected target,"
                    + " writing nothing")
    public String groupDiff(
            final CommandContext context,
            @Argument(index = 0, description = "the path of the group, such as /team/admins") final String path,
            @Option(longName = VAR, description = VAR_DESCRIPTION, required = false) final String var) {
        return compare(context, ElementRef.group(path));
    }

    @Command(
            name = {"realm", "diff"},
            group = "Realms",
            description = "Compare the settings of the opened realm (its realm file, without clients, roles, groups"
                    + " and users) with the realm on the connected target, writing nothing")
    public String realmDiff(
            final CommandContext context,
            @Option(longName = VAR, description = VAR_DESCRIPTION, required = false) final String var) {
        return compare(context, null);
    }

    /** @param ref the element, or {@code null} for the realm, whose name comes from the files */
    private String compare(final CommandContext context, final ElementRef ref) {
        Map<String, String> given = ResolveVariables.parseVars(RealmImportCommands.varsOf(context));
        String folder = this.session.requireOpenedRealm();
        Connection connection = this.session.requireConnection();
        DiffElement diff = this.diffElement.apply(
                new ConsoleQuestions(context.inputReader(), context.outputWriter(), this.session.style()));
        ElementRef element =
                ref != null ? ref : ElementRef.realm(diff.realmName(folder, given, this.session.variables()));
        ElementDiff result = diff.diff(folder, element, connection, given, this.session.variables());
        return String.join(
                System.lineSeparator(),
                result.lines(element, connection.target().name(), folder));
    }
}
