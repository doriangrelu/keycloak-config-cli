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

import java.io.PrintWriter;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.shell.core.command.Command;
import org.springframework.shell.core.command.CommandArgument;
import org.springframework.shell.core.command.CommandContext;
import org.springframework.shell.core.command.CommandHelpRenderer;
import org.springframework.shell.core.command.CommandRegistry;
import org.springframework.shell.core.command.ExitStatus;
import org.springframework.shell.core.command.Help;
import org.springframework.shell.core.utils.Utils;

/**
 * The {@code help} command of the shell: the one of Spring Shell, same name, same text, in the colours of the session
 * (US-011-03). {@code help} lists the commands; {@code help <command>} shows the help of one.
 */
final class ShellHelp extends Help {

    private final ShellSession session;

    ShellHelp(final ShellSession session) {
        this.session = Objects.requireNonNull(session, "session");
    }

    @Override
    public ExitStatus doExecute(final CommandContext context) {
        CommandRegistry registry = context.commandRegistry();
        String name = context.parsedInput().arguments().stream()
                .map(CommandArgument::value)
                .collect(Collectors.joining(" "));
        Command command = registry.getCommandByName(name);
        if (command == null) {
            command = registry.getCommandByAlias(name);
        }
        ShellStyle style = this.session.style();
        PrintWriter writer = context.outputWriter();
        writer.println(
                command == null
                        ? HelpColours.commands(Utils.formatAvailableCommands(registry), style)
                        : HelpColours.command(CommandHelpRenderer.renderHelp(command), style));
        writer.flush();
        return ExitStatus.OK;
    }
}
