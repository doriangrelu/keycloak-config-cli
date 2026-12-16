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
import io.github.doriangrelu.keycloak.config.application.definition.MissingAnswerException;
import io.github.doriangrelu.keycloak.config.application.definition.port.Questions;
import io.github.doriangrelu.keycloak.config.domain.definition.InvalidTemplatedValueException;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import java.io.Console;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.shell.core.InputReader;

/**
 * Asks the questions on the console: free answers, numbered choices with their explanation, yes or no. An invalid
 * answer is asked again. No answer at all (a script) counts as an empty answer: the proposal is taken, a confirmation
 * takes its default, and a question with nothing to take fails with {@link MissingAnswerException}.
 *
 * <p>A proposal is written {@code (default: <value>)}; an optional answer has a help line under its question, which
 * says how to keep the default and how to give nothing. In an airy style each question follows a blank line; with
 * colours, the question is bold and the default and the help are grey.
 */
public final class ConsoleQuestions implements Questions {

    private static final Set<String> YES = Set.of("y", "yes", "o", "oui");
    private static final Set<String> NO = Set.of("n", "no", "non");

    /** The answer that gives no value to an optional question or to a list. */
    private static final String NONE = "-";

    private static final String KEEP_OR_NONE = "Enter keeps the default · " + NONE + " for none";
    private static final String NOTHING = "Enter for none";

    private final InputReader reader;
    private final PrintWriter writer;
    private final ShellStyle style;

    /** Without colours and without blank lines, as in a script. */
    public ConsoleQuestions(final InputReader reader, final PrintWriter writer) {
        this(reader, writer, ShellStyle.plain());
    }

    /** In the style of the session. */
    public ConsoleQuestions(final InputReader reader, final PrintWriter writer, final ShellStyle style) {
        this.reader = Objects.requireNonNull(reader, "reader");
        this.writer = Objects.requireNonNull(writer, "writer");
        this.style = Objects.requireNonNull(style, "style");
    }

    /** Whether someone answers the questions: not a script nor {@code shell.command}, whose reader answers nothing. */
    public boolean canAnswer() {
        return !(this.reader instanceof NoAnswerReader);
    }

    @Override
    public String ask(final String question, final Optional<String> proposed) {
        String prompt = title(question) + proposed.map(this::shownDefault).orElse("") + ": ";
        startQuestion();
        while (true) {
            String answer = read(prompt);
            if (answer == null) {
                return proposed.orElseThrow(() -> new MissingAnswerException(question));
            }
            if (!answer.isEmpty()) {
                return answer;
            }
            if (proposed.isPresent()) {
                return proposed.get();
            }
            askAgain("An answer is required.");
        }
    }

    @Override
    public TemplatedValue askValue(final String question, final Optional<TemplatedValue> proposed) {
        while (true) {
            String answer = ask(question, proposed.map(TemplatedValue::raw));
            try {
                return TemplatedValue.of(answer);
            } catch (InvalidTemplatedValueException e) {
                askAgain(e.getMessage());
            }
        }
    }

    @Override
    public Optional<TemplatedValue> askOptionalValue(final String question, final Optional<TemplatedValue> proposed) {
        String prompt = optionalQuestion(question, proposed.map(TemplatedValue::raw));
        while (true) {
            String answer = read(prompt);
            if (answer == null || answer.isEmpty()) {
                return proposed;
            }
            if (answer.equals(NONE)) {
                return Optional.empty();
            }
            try {
                return Optional.of(TemplatedValue.of(answer));
            } catch (InvalidTemplatedValueException e) {
                askAgain(e.getMessage());
            }
        }
    }

    @Override
    public List<TemplatedValue> askValues(final String question, final List<TemplatedValue> proposed) {
        String shown = proposed.stream().map(TemplatedValue::raw).collect(Collectors.joining(", "));
        String prompt = optionalQuestion(question, proposed.isEmpty() ? Optional.empty() : Optional.of(shown));
        while (true) {
            String answer = read(prompt);
            if (answer == null || answer.isEmpty()) {
                return proposed;
            }
            if (answer.equals(NONE)) {
                return List.of();
            }
            try {
                return Arrays.stream(answer.split(","))
                        .map(String::strip)
                        .filter(value -> !value.isEmpty())
                        .map(TemplatedValue::of)
                        .toList();
            } catch (InvalidTemplatedValueException e) {
                askAgain(e.getMessage());
            }
        }
    }

    @Override
    public <T> T choose(final String question, final List<Choice<T>> choices, final Optional<T> proposed) {
        if (this.reader instanceof SelectingReader selecting) {
            if (choices.isEmpty()) {
                return proposed.orElseThrow(() -> new MissingAnswerException(question));
            }
            int start = 0;
            for (int i = 0; i < choices.size(); i++) {
                if (proposed.filter(choices.get(i).value()::equals).isPresent()) {
                    start = i;
                    break;
                }
            }
            startQuestion();
            return choices.get(selecting.selectOne(question, optionsOf(choices), start))
                    .value();
        }
        startQuestion();
        this.writer.println(title(question));
        for (int i = 0; i < choices.size(); i++) {
            Choice<T> choice = choices.get(i);
            boolean current = proposed.filter(choice.value()::equals).isPresent();
            this.writer.println(numbered(i + 1, choice, current));
        }
        this.writer.flush();
        while (true) {
            String answer = read("  Number: ");
            if (answer == null) {
                return proposed.orElseThrow(() -> new MissingAnswerException(question));
            }
            if (answer.isEmpty() && proposed.isPresent()) {
                return proposed.get();
            }
            Optional<Integer> number = numberOf(answer).filter(n -> n >= 1 && n <= choices.size());
            if (number.isPresent()) {
                return choices.get(number.get() - 1).value();
            }
            askAgain("Answer with a number from 1 to " + choices.size() + ".");
        }
    }

    @Override
    public <T> List<T> chooseMany(final String question, final List<Choice<T>> choices, final List<T> proposed) {
        if (choices.isEmpty()) {
            return List.of();
        }
        if (this.reader instanceof SelectingReader selecting) {
            Set<Integer> checked = new HashSet<>();
            for (int i = 0; i < choices.size(); i++) {
                if (proposed.contains(choices.get(i).value())) {
                    checked.add(i);
                }
            }
            startQuestion();
            Set<Integer> chosen = selecting.selectMany(question, optionsOf(choices), checked);
            List<T> values = new ArrayList<>();
            for (int i = 0; i < choices.size(); i++) {
                if (chosen.contains(i)) {
                    values.add(choices.get(i).value());
                }
            }
            return values;
        }
        startQuestion();
        this.writer.println(title(question));
        List<Integer> proposedNumbers = new ArrayList<>();
        for (int i = 0; i < choices.size(); i++) {
            Choice<T> choice = choices.get(i);
            boolean current = proposed.contains(choice.value());
            if (current) {
                proposedNumbers.add(i + 1);
            }
            this.writer.println(numbered(i + 1, choice, current));
        }
        String shown = proposedNumbers.stream().map(String::valueOf).collect(Collectors.joining(", "));
        this.writer.println("  Numbers" + (proposedNumbers.isEmpty() ? "" : shownDefault(shown)));
        String prompt = help(!proposedNumbers.isEmpty());
        while (true) {
            String answer = read(prompt);
            if (answer == null || answer.isEmpty()) {
                return proposed;
            }
            if (answer.equals(NONE)) {
                return List.of();
            }
            Optional<Set<Integer>> numbers = numbersOf(answer, choices.size());
            if (numbers.isPresent()) {
                List<T> chosen = new ArrayList<>();
                for (int i = 1; i <= choices.size(); i++) {
                    if (numbers.get().contains(i)) {
                        chosen.add(choices.get(i - 1).value());
                    }
                }
                return chosen;
            }
            askAgain("Answer with numbers from 1 to " + choices.size() + ", separated by commas.");
        }
    }

    @Override
    public String askSecret(final String question) {
        String prompt = title(question) + ": ";
        startQuestion();
        while (true) {
            String answer = readSecret(prompt);
            if (answer == null) {
                throw new MissingAnswerException(question);
            }
            if (!answer.isEmpty()) {
                return answer;
            }
            askAgain("An answer is required.");
        }
    }

    @Override
    public boolean confirm(final String question, final boolean byDefault) {
        String prompt = title(question) + (byDefault ? " [Y/n]" : " [y/N]") + ": ";
        startQuestion();
        while (true) {
            String answer = read(prompt);
            if (answer == null) {
                return byDefault;
            }
            answer = answer.toLowerCase(Locale.ROOT);
            if (answer.isEmpty()) {
                return byDefault;
            }
            if (YES.contains(answer)) {
                return true;
            }
            if (NO.contains(answer)) {
                return false;
            }
            askAgain("Answer yes or no.");
        }
    }

    @Override
    public void tell(final String message) {
        this.writer.println("  " + this.style.paint(Tone.WARNING, this.style.warn() + " " + message));
        this.writer.flush();
    }

    /** A blank line before the question, in an airy style only. */
    private void startQuestion() {
        if (this.style.airy()) {
            this.writer.println();
            this.writer.flush();
        }
    }

    /** The question, in bold: {@code ? <question>}. */
    private String title(final String question) {
        return this.style.paint(Tone.TITLE, "? " + question);
    }

    /** The proposal, in grey: {@code  (default: <value>)}. */
    private String shownDefault(final String value) {
        return " " + this.style.paint(Tone.MUTED, "(default: " + value + ")");
    }

    /** A numbered choice: its label, then its explanation in grey. */
    private String numbered(final int number, final Choice<?> choice, final boolean current) {
        return "  " + number + ". " + choice.label() + " "
                + this.style.paint(Tone.MUTED, "— " + choice.explanation() + (current ? " (current)" : ""));
    }

    /**
     * Writes the question of an optional answer and its help line, after a blank line in an airy style; returns the
     * prompt of the answer.
     */
    private String optionalQuestion(final String question, final Optional<String> proposed) {
        startQuestion();
        this.writer.println(title(question) + proposed.map(this::shownDefault).orElse(""));
        return help(proposed.isPresent());
    }

    /**
     * Writes the grey help line of an optional answer, which says how to keep the default and how to give nothing;
     * returns the prompt of the answer, on the next line.
     */
    private String help(final boolean withDefault) {
        this.writer.println("  " + this.style.paint(Tone.MUTED, withDefault ? KEEP_OR_NONE : NOTHING));
        return "  " + this.style.pointer() + " ";
    }

    /** Why the answer is asked again, in yellow after the warning symbol. */
    private void askAgain(final String reason) {
        this.writer.println("  " + this.style.paint(Tone.WARNING, this.style.warn() + " " + reason));
    }

    /**
     * The secret typed without echo, or null when there is none to read, as in a script. The reader hides the input
     * when it can; otherwise the system console does; as a last resort (no terminal at all, such as a pipe) the input is
     * read in clear, after a warning that says so: the question is then still answered rather than lost.
     */
    private String readSecret(final String prompt) {
        if (this.reader instanceof NoAnswerReader) {
            // a script answers nothing: its output gets no prompt left without an answer
            return null;
        }
        boolean selecting = this.reader instanceof SelectingReader;
        if (hidesInput(this.reader)) {
            if (!selecting) {
                // written here, as plain text: the reader is given no prompt, which it would write once more
                this.writer.print(prompt);
            }
            this.writer.flush();
            try {
                // a selecting reader writes the prompt and escapes it; the others have none to take for a format
                return asText(this.reader.readPassword(selecting ? prompt : ""));
            } catch (CommandCancelledException cancelled) {
                throw cancelled;
            } catch (UnsupportedOperationException cannotHide) {
                // the reader announced a hidden input it does not give: nothing more can be done for the prompt
                return read("");
            } catch (Exception e) {
                return null;
            }
        }
        // the reader has no hidden input: the console or, failing that, a plain read; the prompt is not written yet
        Console console = System.console();
        if (console != null && console.isTerminal()) {
            return asText(console.readPassword("%s", prompt));
        }
        this.writer.println("  Warning: this input cannot be hidden, what you type is echoed.");
        return read(prompt);
    }

    /** Whether the reader gives a hidden input of its own, that is whether it overrides the default of the interface. */
    private static boolean hidesInput(final InputReader reader) {
        try {
            return !reader.getClass().getMethod("readPassword", String.class).isDefault();
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    /** The text of the characters, which are then erased; null when nothing could be read. */
    private static String asText(final char[] typed) {
        if (typed == null) {
            return null;
        }
        String text = new String(typed);
        Arrays.fill(typed, '\0');
        return text;
    }

    /** The answer, or null when there is none to read: a script does not answer, and the question takes its proposal. */
    private String read(final String prompt) {
        boolean selecting = this.reader instanceof SelectingReader;
        if (!selecting) {
            // written here: the reader is given no prompt, which it would write once more
            this.writer.print(prompt);
        }
        // the lines of the question are on the screen before the reader writes anything
        this.writer.flush();
        String answer;
        try {
            answer = this.reader.readInput(selecting ? prompt : "");
        } catch (CommandCancelledException cancelled) {
            throw cancelled;
        } catch (Exception e) {
            return null;
        }
        return answer == null ? null : answer.trim();
    }

    private static <T> List<SelectorOption> optionsOf(final List<Choice<T>> choices) {
        return choices.stream()
                .map(choice -> new SelectorOption(choice.label(), choice.explanation()))
                .toList();
    }

    /** The numbers of a comma separated answer, none outside 1 to {@code max}; empty when the answer is invalid. */
    private static Optional<Set<Integer>> numbersOf(final String answer, final int max) {
        Set<Integer> numbers = new HashSet<>();
        for (String part : answer.split(",")) {
            String text = part.strip();
            if (text.isEmpty()) {
                continue;
            }
            Optional<Integer> number = numberOf(text).filter(n -> n >= 1 && n <= max);
            if (number.isEmpty()) {
                return Optional.empty();
            }
            numbers.add(number.get());
        }
        return numbers.isEmpty() ? Optional.empty() : Optional.of(numbers);
    }

    private static Optional<Integer> numberOf(final String answer) {
        try {
            return Optional.of(Integer.parseInt(answer));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }
}
