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

import io.github.doriangrelu.keycloak.config.application.definition.DeleteElement;
import io.github.doriangrelu.keycloak.config.application.definition.DeletionRefusedException;
import io.github.doriangrelu.keycloak.config.domain.definition.DeletionPlan;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ElementRef;
import java.io.PrintWriter;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import org.springframework.shell.core.command.CommandContext;

/**
 * The run of {@code client delete}, {@code role delete} and {@code group delete} (ADR-015): the plan, refused by an
 * exception (code 2); what the next import deletes on the target when connected; the question, unless {@code --apply}
 * is given; the writing.
 */
final class ElementDeletion {

    private final DeleteElement deleteElement;
    private final ShellSession session;
    private final SessionDeclarationWarning declarationWarning;

    ElementDeletion(
            final DeleteElement deleteElement,
            final ShellSession session,
            final SessionDeclarationWarning declarationWarning) {
        this.deleteElement = Objects.requireNonNull(deleteElement, "deleteElement");
        this.session = Objects.requireNonNull(session, "session");
        this.declarationWarning = Objects.requireNonNull(declarationWarning, "declarationWarning");
    }

    /**
     * @param name the identifier of the element in the success line, which stands out between {@code before} and
     *     {@code after}
     */
    String delete(
            final CommandContext context,
            final ElementRef element,
            final boolean apply,
            final String before,
            final String name,
            final String after) {
        String folder = this.session.requireOpenedRealm();
        ShellStyle style = this.session.style();
        PrintWriter writer = context.outputWriter();
        DeletionPlan plan = laidOut(() -> this.deleteElement.plan(
                folder, element, text -> writer.println(style.paint(Tone.WARNING, style.warn() + " " + text))));
        DeletionLines.of(style, plan).forEach(writer::println);
        ConsoleQuestions questions = new ConsoleQuestions(context.inputReader(), writer, style);
        this.declarationWarning.afterDeletion(questions, folder, plan).ifPresent(writer::println);
        writer.flush();
        if (!apply && !questions.confirm("Delete these elements?", false)) {
            return style.paint(Tone.MUTED, "Nothing written: run again with --apply");
        }
        // the files are read again: a citation to handle by hand added since the plan refuses it as well
        List<String> written = laidOut(() -> this.deleteElement.apply(folder, plan));
        if (written.isEmpty()) {
            return style.paint(Tone.MUTED, "Nothing written: the files already match");
        }
        String count = written.size() == 1 ? "1 file written" : written.size() + " files written";
        return style.paint(Tone.SUCCESS, style.ok() + " " + before)
                + style.paint(Tone.NAME, name)
                + style.paint(Tone.SUCCESS, after + " deleted: " + count);
    }

    /** Runs a step of the deletion, a refusal laid out like the plan. */
    private static <T> T laidOut(final Supplier<T> step) {
        try {
            return step.get();
        } catch (DeletionRefusedException e) {
            // a message, as every failure: plain, the shell paints it
            throw new RefusedDeletionException(
                    String.join("\n", DeletionLines.refused(ShellStyle.plain(), e.plan())), e);
        }
    }
}
