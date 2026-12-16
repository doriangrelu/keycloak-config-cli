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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.doriangrelu.keycloak.config.application.definition.Choice;
import io.github.doriangrelu.keycloak.config.application.definition.MissingAnswerException;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.shell.core.InputReader;

class ConsoleQuestionsTest {

    private final StringWriter output = new StringWriter();

    private ConsoleQuestions answering(final String... answers) {
        return new ConsoleQuestions(reading(answers), new PrintWriter(this.output, true));
    }

    private ConsoleQuestions answering(final ShellStyle style, final String... answers) {
        return new ConsoleQuestions(reading(answers), new PrintWriter(this.output, true), style);
    }

    private static InputReader reading(final String... answers) {
        Deque<String> pending = new ArrayDeque<>(Arrays.asList(answers));
        return new InputReader() {
            @Override
            public String readInput() {
                return pending.poll();
            }

            @Override
            public String readInput(final String prompt) {
                return pending.poll();
            }
        };
    }

    /** What was written, with the line separator of the platform read as a newline. */
    private String shown() {
        return this.output.toString().replace("\r\n", "\n");
    }

    private static final ShellStyle COLOURED = ShellStyle.of(true, false, StandardCharsets.UTF_8);
    private static final String RESET = "\u001b[0m";
    private static final String BOLD = "\u001b[1m";
    private static final String GREY = "\u001b[90m";
    private static final String YELLOW = "\u001b[33m";

    private static final List<Choice<String>> TYPES = List.of(
            new Choice<>("spa", "Front-end application (SPA)", "runs in the browser, cannot keep a secret"),
            new Choice<>("web", "Web application with a server", "the secret stays on the server"),
            new Choice<>("service", "Service to service", "calls other services with its own rights"));

    @Test
    void aReaderCanAnswerButNotTheReaderOfAScript() {
        assertThat(answering().canAnswer()).isTrue();
        assertThat(new ConsoleQuestions(NoAnswerReader.INSTANCE, new PrintWriter(this.output, true)).canAnswer())
                .isFalse();
    }

    @Test
    void anEmptyAnswerTakesTheProposedValue() {
        assertThat(answering("").ask("Client id", Optional.of("frontend"))).isEqualTo("frontend");
    }

    @Test
    void anEmptyAnswerWithoutProposalIsAskedAgain() {
        assertThat(answering("", "frontend").ask("Client id", Optional.empty())).isEqualTo("frontend");
    }

    @Test
    void aChoiceIsAnsweredByItsNumber() {
        assertThat(answering("2").choose("Application type", TYPES, Optional.empty()))
                .isEqualTo("web");
        assertThat(this.output.toString())
                .contains("  2. Web application with a server — the secret stays on the server");
    }

    @Test
    void anInvalidChoiceIsAskedAgain() {
        assertThat(answering("7", "x", "1").choose("Application type", TYPES, Optional.empty()))
                .isEqualTo("spa");
        assertThat(this.output.toString().lines().filter(line -> line.contains("Answer with a number")))
                .hasSize(2);
    }

    @Test
    void anEmptyChoiceTakesTheProposedValue() {
        assertThat(answering("").choose("Application type", TYPES, Optional.of("service")))
                .isEqualTo("service");
    }

    @Test
    void severalNumbersChooseSeveralValues() {
        assertThat(answering("3, 1").chooseMany("Types", TYPES, List.of())).containsExactly("spa", "service");
        assertThat(this.output.toString())
                .contains("  2. Web application with a server — the secret stays on the server");
        assertThat(shown()).contains("  Numbers\n  Enter for none\n  ❯ ");
    }

    @Test
    void enterKeepsTheProposedValues() {
        assertThat(answering("").chooseMany("Types", TYPES, List.of("web", "service")))
                .containsExactly("web", "service");
        assertThat(this.output.toString())
                .contains("  2. Web application with a server — the secret stays on the server (current)");
        assertThat(shown()).contains("  Numbers (default: 2, 3)\n  Enter keeps the default · - for none\n  ❯ ");
    }

    @Test
    void aDashChoosesNone() {
        assertThat(answering("-").chooseMany("Types", TYPES, List.of("web"))).isEmpty();
    }

    @Test
    void aNumberOutOfTheListIsAskedAgain() {
        assertThat(answering("1,9", "x", "2").chooseMany("Types", TYPES, List.of()))
                .containsExactly("web");
        assertThat(this.output.toString().lines().filter(line -> line.contains("Answer with numbers")))
                .hasSize(2);
    }

    @Test
    void withoutAnswerTheProposalIsTaken() {
        assertThat(answering().chooseMany("Types", TYPES, List.of("web"))).containsExactly("web");
        assertThat(answering().chooseMany("Types", TYPES, List.of())).isEmpty();
    }

    @Test
    void duplicatesAreIgnored() {
        assertThat(answering("2,2,1,2").chooseMany("Types", TYPES, List.of())).containsExactly("spa", "web");
    }

    @Test
    void withoutChoicesNothingIsAsked() {
        assertThat(answering().chooseMany("Types", List.<Choice<String>>of(), List.of()))
                .isEmpty();
        assertThat(this.output.toString()).isEmpty();
    }

    @Test
    void confirmUnderstandsEnglishAndFrench() {
        assertThat(answering("oui").confirm("Continue?", false)).isTrue();
        assertThat(answering("n").confirm("Continue?", true)).isFalse();
        assertThat(answering("").confirm("Continue?", false)).isFalse();
        assertThat(answering("maybe", "yes").confirm("Continue?", false)).isTrue();
    }

    @Test
    void aMissingAnswerFailsInsteadOfWaiting() {
        assertThatThrownBy(() -> answering().ask("Client id", Optional.empty()))
                .isInstanceOf(MissingAnswerException.class)
                .hasMessageContaining("Client id");
    }

    @Test
    void withoutAnswerAProposalIsTaken() {
        ConsoleQuestions script = answering();

        assertThat(script.ask("Client id", Optional.of("frontend"))).isEqualTo("frontend");
        assertThat(script.askValue("Application URL", Optional.of(TemplatedValue.of("{{appUrl}}"))))
                .isEqualTo(TemplatedValue.of("{{appUrl}}"));
        assertThat(script.askOptionalValue("Name", Optional.of(TemplatedValue.of("Shop"))))
                .contains(TemplatedValue.of("Shop"));
        assertThat(script.askValues("Redirect URIs", List.of(TemplatedValue.of("a"))))
                .containsExactly(TemplatedValue.of("a"));
        assertThat(script.choose("Application type", TYPES, Optional.of("service")))
                .isEqualTo("service");
        assertThat(script.confirm("Continue?", false)).isFalse();
        assertThat(script.confirm("Continue?", true)).isTrue();
    }

    @Test
    void withoutAnswerNothingIsGivenWhenNothingIsProposed() {
        ConsoleQuestions script = answering();

        assertThat(script.askOptionalValue("Name", Optional.empty())).isEmpty();
        assertThat(script.askValues("Web origins", List.of())).isEmpty();
    }

    @Test
    void withoutAnswerAndWithoutProposalTheQuestionFails() {
        assertThatThrownBy(() -> answering().ask("Client id", Optional.empty()))
                .isInstanceOf(MissingAnswerException.class);
        assertThatThrownBy(() -> answering().askValue("Application URL", Optional.empty()))
                .isInstanceOf(MissingAnswerException.class);
        assertThatThrownBy(() -> answering().choose("Application type", TYPES, Optional.empty()))
                .isInstanceOf(MissingAnswerException.class)
                .hasMessageContaining("Application type");
    }

    @Test
    void anOptionalValueSaysHowToKeepAndClearIt() {
        answering("").askOptionalValue("Name", Optional.of(TemplatedValue.of("Shop")));
        answering("").askOptionalValue("Description", Optional.empty());

        assertThat(shown())
                .isEqualTo("? Name (default: Shop)\n  Enter keeps the default · - for none\n  ❯ "
                        + "? Description\n  Enter for none\n  ❯ ");
    }

    @Test
    void aListSaysHowToKeepAndClearIt() {
        answering("").askValues("Redirect URIs", List.of(TemplatedValue.of("{{appUrl}}/*")));
        answering("").askValues("Web origins", List.of());

        assertThat(shown())
                .isEqualTo("? Redirect URIs (default: {{appUrl}}/*)\n  Enter keeps the default · - for none\n  ❯ "
                        + "? Web origins\n  Enter for none\n  ❯ ");
    }

    @Test
    void aValueMayHoldVariables() {
        assertThat(answering("{{env}}-mon-realm").askValue("Realm name", Optional.empty()))
                .isEqualTo(TemplatedValue.of("{{env}}-mon-realm"));
    }

    @Test
    void anInvalidPlaceholderIsAskedAgain() {
        assertThat(answering("{{env-mon-realm", "{{env}}-mon-realm").askValue("Realm name", Optional.empty()))
                .isEqualTo(TemplatedValue.of("{{env}}-mon-realm"));
        assertThat(this.output.toString()).contains("Invalid value '{{env-mon-realm'");
    }

    @Test
    void anEmptyValueTakesTheProposedOne() {
        assertThat(answering("").askValue("Application URL", Optional.of(TemplatedValue.of("{{appUrl}}"))))
                .isEqualTo(TemplatedValue.of("{{appUrl}}"));
    }

    @Test
    void aMissingValueFailsInsteadOfWaiting() {
        assertThatThrownBy(() -> answering().askValue("Realm name", Optional.empty()))
                .isInstanceOf(MissingAnswerException.class)
                .hasMessageContaining("Realm name");
    }

    @Test
    void anEmptyOptionalValueTakesTheProposedOne() {
        assertThat(answering("").askOptionalValue("Root URL", Optional.of(TemplatedValue.of("{{appUrl}}"))))
                .contains(TemplatedValue.of("{{appUrl}}"));
    }

    @Test
    void aDashClearsAnOptionalValue() {
        assertThat(answering("-").askOptionalValue("Root URL", Optional.of(TemplatedValue.of("{{appUrl}}"))))
                .isEmpty();
    }

    @Test
    void anOptionalValueWithoutProposalMayBeEmpty() {
        assertThat(answering("").askOptionalValue("Root URL", Optional.empty())).isEmpty();
        assertThat(this.output.toString()).doesNotContain("An answer is required");
        assertThat(answering("https://a").askOptionalValue("Root URL", Optional.empty()))
                .contains(TemplatedValue.of("https://a"));
    }

    @Test
    void valuesAreSplitOnCommas() {
        assertThat(answering("{{appUrl}}/* , https://a/*").askValues("Redirect URIs", List.of()))
                .containsExactly(TemplatedValue.of("{{appUrl}}/*"), TemplatedValue.of("https://a/*"));
        assertThat(answering("a,,b,").askValues("Redirect URIs", List.of()))
                .containsExactly(TemplatedValue.of("a"), TemplatedValue.of("b"));
    }

    @Test
    void anEmptyListAnswerTakesTheProposal() {
        List<TemplatedValue> proposed = List.of(TemplatedValue.of("a"), TemplatedValue.of("b"));
        assertThat(answering("").askValues("Redirect URIs", proposed)).isEqualTo(proposed);
        assertThat(shown()).contains("? Redirect URIs (default: a, b)\n  Enter keeps the default · - for none\n");
    }

    @Test
    void aPlainQuestionShowsItsDefaultInClearWithoutABlankLine() {
        answering("", "").ask("Name", Optional.of("Shop"));
        answering("").confirm("Sure?", false);

        assertThat(shown()).isEqualTo("? Name (default: Shop): ? Sure? [y/N]: ");
    }

    @Test
    void anAiryQuestionHasABlankLineBeforeItAndItsDefaultInGrey() {
        answering(COLOURED, "").ask("Name", Optional.of("Shop"));
        answering(COLOURED, "").confirm("Sure?", false);

        assertThat(shown())
                .isEqualTo("\n" + BOLD + "? Name" + RESET + " " + GREY + "(default: Shop)" + RESET + ": " + "\n" + BOLD
                        + "? Sure?" + RESET + " [y/N]: ");
    }

    @Test
    void anAiryOptionalQuestionHasItsHelpLineInGrey() {
        answering(COLOURED, "").askOptionalValue("Description", Optional.of(TemplatedValue.of("Shop front")));
        answering(COLOURED, "").askOptionalValue("Description", Optional.empty());

        assertThat(shown())
                .isEqualTo("\n" + BOLD + "? Description" + RESET + " " + GREY + "(default: Shop front)" + RESET + "\n"
                        + "  " + GREY + "Enter keeps the default · - for none" + RESET + "\n  ❯ "
                        + "\n" + BOLD + "? Description" + RESET + "\n"
                        + "  " + GREY + "Enter for none" + RESET + "\n  ❯ ");
    }

    @Test
    void anAiryListOfNumbersShowsItsDefaultAndItsHelp() {
        answering(COLOURED, "").chooseMany("Types", TYPES, List.of("spa", "service"));

        assertThat(shown())
                .startsWith("\n" + BOLD + "? Types" + RESET + "\n")
                .contains("  2. Web application with a server " + GREY + "— the secret stays on the server" + RESET
                        + "\n")
                .endsWith("  Numbers " + GREY + "(default: 1, 3)" + RESET + "\n" + "  " + GREY
                        + "Enter keeps the default · - for none" + RESET + "\n  ❯ ");
    }

    @Test
    void anAnswerAskedAgainSaysWhyInYellow() {
        answering(COLOURED, "", "frontend").ask("Client id", Optional.empty());
        answering("", "frontend").ask("Client id", Optional.empty());

        assertThat(shown())
                .contains("  " + YELLOW + "⚠ An answer is required." + RESET + "\n")
                .contains("  ⚠ An answer is required.\n");
    }

    @Test
    void anAirySelectionHasABlankLineBeforeTheList() {
        FakeSelectingReader reader = new FakeSelectingReader();
        reader.one = 1;

        new ConsoleQuestions(reader, new PrintWriter(this.output, true), COLOURED)
                .choose("Application type", TYPES, Optional.empty());

        assertThat(shown()).isEqualTo("\n");
    }

    @Test
    void aSelectingReaderGetsTheColouredPromptAndTheHelpLineIsWritten() {
        FakeSelectingReader reader = new FakeSelectingReader();
        reader.answers.add("frontend");
        reader.answers.add("");
        ConsoleQuestions questions = new ConsoleQuestions(reader, new PrintWriter(this.output, true), COLOURED);

        questions.ask("Client id", Optional.empty());
        questions.askOptionalValue("Name", Optional.of(TemplatedValue.of("x")));

        assertThat(reader.prompts).containsExactly(BOLD + "? Client id" + RESET + ": ", "  ❯ ");
        assertThat(shown())
                .isEqualTo("\n\n" + BOLD + "? Name" + RESET + " " + GREY + "(default: x)" + RESET + "\n" + "  " + GREY
                        + "Enter keeps the default · - for none" + RESET + "\n");
    }

    @Test
    void aDashGivesNoValue() {
        assertThat(answering("-").askValues("Redirect URIs", List.of(TemplatedValue.of("a"))))
                .isEmpty();
    }

    @Test
    void anInvalidValueInAListIsAskedAgain() {
        assertThat(answering("a,{{env", "a,b").askValues("Redirect URIs", List.of()))
                .containsExactly(TemplatedValue.of("a"), TemplatedValue.of("b"));
        assertThat(this.output.toString()).contains("Invalid value '{{env'");
    }

    @Test
    void aMessageIsPrintedIndented() {
        answering().tell("Client 'x' already exists");

        assertThat(this.output.toString()).contains("  ⚠ Client 'x' already exists");
    }

    @Test
    void aColouredMessageIsAYellowWarning() {
        answering(COLOURED).tell("Client 'x' already exists");

        assertThat(this.output.toString())
                .isEqualTo("  " + COLOURED.paint(Tone.WARNING, "⚠ Client 'x' already exists") + System.lineSeparator());
    }

    /** A reader that hides what is typed: a password is read by {@code readPassword}, never by {@code readInput}. */
    private static final class HiddenInputReader implements InputReader {

        private final Deque<String> secrets;
        private int echoedReads;

        HiddenInputReader(final String... secrets) {
            this.secrets = new ArrayDeque<>(Arrays.asList(secrets));
        }

        @Override
        public String readInput() {
            this.echoedReads++;
            return null;
        }

        @Override
        public String readInput(final String prompt) {
            this.echoedReads++;
            return null;
        }

        @Override
        public char[] readPassword(final String prompt) {
            String secret = this.secrets.poll();
            return secret == null ? null : secret.toCharArray();
        }
    }

    @Test
    void askSecretDoesNotEcho() {
        HiddenInputReader reader = new HiddenInputReader("s3cr3t-value");
        ConsoleQuestions questions = new ConsoleQuestions(reader, new PrintWriter(this.output, true));

        assertThat(questions.askSecret("Password of 'admin'")).isEqualTo("s3cr3t-value");

        assertThat(reader.echoedReads).isZero();
        assertThat(this.output.toString()).doesNotContain("s3cr3t-value");
    }

    @Test
    void askSecretFailsInScriptMode() {
        HiddenInputReader reader = new HiddenInputReader();
        ConsoleQuestions questions = new ConsoleQuestions(reader, new PrintWriter(this.output, true));

        assertThatThrownBy(() -> questions.askSecret("Password of 'admin'"))
                .isInstanceOf(MissingAnswerException.class)
                .hasMessageContaining("Password of 'admin'");
        assertThat(reader.echoedReads).isZero();
    }

    @Test
    void askSecretInAScriptWritesNoPrompt() {
        ConsoleQuestions questions = new ConsoleQuestions(NoAnswerReader.INSTANCE, new PrintWriter(this.output, true));

        assertThatThrownBy(() -> questions.askSecret("Secret of client 'kcc'"))
                .isInstanceOf(MissingAnswerException.class);
        // the output of a script stays as it was: no prompt left without an answer
        assertThat(this.output.toString()).isEmpty();
    }

    @Test
    void askSecretAsksAgainOnAnEmptyAnswer() {
        ConsoleQuestions questions =
                new ConsoleQuestions(new HiddenInputReader("", "second"), new PrintWriter(this.output, true));

        assertThat(questions.askSecret("Password of 'admin'")).isEqualTo("second");
        assertThat(this.output.toString()).contains("An answer is required.");
    }

    @Test
    void askSecretWithAReaderThatCannotHideFailsInScriptMode() {
        // the default readPassword of the reader is not supported, and a test has no terminal to fall back to
        ConsoleQuestions questions = answering();

        assertThatThrownBy(() -> questions.askSecret("Password of 'admin'")).isInstanceOf(MissingAnswerException.class);
    }

    /** A reader that takes the prompt for a format, as the one of the console does. */
    private static final class FormattingReader implements InputReader {

        private final List<String> shown = new ArrayList<>();

        @Override
        public char[] readPassword(final String prompt) {
            this.shown.add(String.format(prompt));
            return "typed".toCharArray();
        }
    }

    @Test
    void aPercentSignInTheQuestionIsNeverAFormat() {
        FormattingReader reader = new FormattingReader();
        ConsoleQuestions questions = new ConsoleQuestions(reader, new PrintWriter(this.output, true));

        assertThat(questions.askSecret("Password of '100%d%s'")).isEqualTo("typed");

        // the question is written by the console as plain text; the reader gets no prompt to take for a format
        assertThat(this.output.toString()).contains("? Password of '100%d%s': ");
        assertThat(reader.shown).singleElement().isEqualTo("");
    }

    /** A reader that chooses in lists and records what it was asked; it writes the prompt of a text question. */
    private static final class FakeSelectingReader implements SelectingReader {

        private final Deque<String> answers = new ArrayDeque<>();
        private int one;
        private Set<Integer> many = Set.of();
        private RuntimeException failure;
        private int start = -1;
        private Set<Integer> checkedAtStart;
        private List<SelectorOption> options;
        private int selections;
        private final List<String> prompts = new ArrayList<>();

        @Override
        public String readInput() {
            return readInput("");
        }

        @Override
        public String readInput(final String prompt) {
            this.prompts.add(prompt);
            if (this.failure != null) {
                throw this.failure;
            }
            return this.answers.poll();
        }

        @Override
        public char[] readPassword(final String prompt) {
            this.prompts.add(prompt);
            if (this.failure != null) {
                throw this.failure;
            }
            return "typed".toCharArray();
        }

        @Override
        public int selectOne(final String question, final List<SelectorOption> options, final int start) {
            this.selections++;
            if (this.failure != null) {
                throw this.failure;
            }
            this.options = options;
            this.start = start;
            return this.one;
        }

        @Override
        public Set<Integer> selectMany(
                final String question, final List<SelectorOption> options, final Set<Integer> checked) {
            this.selections++;
            this.options = options;
            this.checkedAtStart = checked;
            return this.many;
        }
    }

    private ConsoleQuestions with(final SelectingReader reader) {
        return new ConsoleQuestions(reader, new PrintWriter(this.output, true));
    }

    @Test
    void aSelectingReaderChoosesWithTheArrows() {
        FakeSelectingReader reader = new FakeSelectingReader();
        reader.one = 1;

        assertThat(with(reader).choose("Application type", TYPES, Optional.empty()))
                .isEqualTo("web");

        assertThat(this.output.toString()).doesNotContain("Number:").doesNotContain("1. ");
    }

    @Test
    void theProposalIsTheStartOfTheList() {
        FakeSelectingReader reader = new FakeSelectingReader();

        with(reader).choose("Application type", TYPES, Optional.of("service"));
        assertThat(reader.start).isEqualTo(2);

        with(reader).choose("Application type", TYPES, Optional.empty());
        assertThat(reader.start).isZero();
    }

    @Test
    void aProposalOutsideTheListStartsAtTheFirst() {
        FakeSelectingReader reader = new FakeSelectingReader();
        reader.start = 5;

        with(reader).choose("Application type", TYPES, Optional.of("unknown"));

        assertThat(reader.start).isZero();
    }

    @Test
    void theProposalsAreChecked() {
        FakeSelectingReader reader = new FakeSelectingReader();
        reader.many = Set.of(2, 0);

        List<String> chosen = with(reader).chooseMany("Types", TYPES, List.of("web", "service"));

        assertThat(reader.checkedAtStart).containsExactlyInAnyOrder(1, 2);
        assertThat(chosen).containsExactly("spa", "service");
    }

    @Test
    void optionsCarryTheLabelAndTheExplanation() {
        FakeSelectingReader reader = new FakeSelectingReader();

        with(reader).choose("Application type", TYPES, Optional.empty());

        assertThat(reader.options)
                .contains(new SelectorOption("Web application with a server", "the secret stays on the server"));
    }

    @Test
    void aCancelledQuestionIsNotAnEmptyAnswer() {
        FakeSelectingReader reader = new FakeSelectingReader();
        reader.failure = new CommandCancelledException();
        ConsoleQuestions questions = with(reader);

        assertThatThrownBy(() -> questions.ask("Client id", Optional.of("frontend")))
                .isInstanceOf(CommandCancelledException.class);
        assertThatThrownBy(() -> questions.askOptionalValue("Name", Optional.of(TemplatedValue.of("x"))))
                .isInstanceOf(CommandCancelledException.class);
        assertThatThrownBy(() -> questions.choose("Application type", TYPES, Optional.of("web")))
                .isInstanceOf(CommandCancelledException.class);
        assertThatThrownBy(() -> questions.confirm("Sure?", true)).isInstanceOf(CommandCancelledException.class);
        assertThatThrownBy(() -> questions.askSecret("Password")).isInstanceOf(CommandCancelledException.class);
    }

    @Test
    void thePromptIsWrittenOnce() {
        // a reader of the console writes the prompt it receives, to the same output
        PrintWriter shared = new PrintWriter(this.output, true);
        InputReader writing = new InputReader() {
            @Override
            public String readInput() {
                return readInput("");
            }

            @Override
            public String readInput(final String prompt) {
                shared.print(prompt);
                return "frontend";
            }
        };

        new ConsoleQuestions(writing, shared).ask("Client id", Optional.empty());

        assertThat(this.output.toString().split("\\? Client id: ", -1)).hasSize(2);
    }

    @Test
    void aSelectingReaderWritesTheTextPromptItself() {
        FakeSelectingReader reader = new FakeSelectingReader();
        reader.answers.add("frontend");

        assertThat(with(reader).ask("Client id", Optional.empty())).isEqualTo("frontend");

        assertThat(reader.prompts).containsExactly("? Client id: ");
        assertThat(this.output.toString()).doesNotContain("Client id");
    }

    @Test
    void aPercentInAQuestionOrALabel() {
        List<Choice<String>> percent = List.of(new Choice<>("a", "50% off", "100%d of it"));

        assertThat(answering("1").choose("Folder 100%", percent, Optional.empty()))
                .isEqualTo("a");
        FakeSelectingReader reader = new FakeSelectingReader();
        assertThat(with(reader).choose("Folder 100%", percent, Optional.empty()))
                .isEqualTo("a");

        // a plain question and a secret reach a selecting reader as they are: it escapes them, once
        reader.answers.add("x");
        with(reader).ask("Folder 100%", Optional.empty());
        with(reader).askSecret("Password of '100%'");
        assertThat(reader.prompts).containsExactly("? Folder 100%: ", "? Password of '100%': ");

        // without a selecting reader the console writes the question itself, and the reader gets none
        FormattingReader formatting = new FormattingReader();
        new ConsoleQuestions(formatting, new PrintWriter(this.output, true)).askSecret("Password of '100%'");
        assertThat(this.output.toString()).contains("? Password of '100%': ");
        assertThat(formatting.shown).containsExactly("");
    }

    @Test
    void anEmptyListNeverReachesTheSelector() {
        FakeSelectingReader reader = new FakeSelectingReader();
        ConsoleQuestions questions = with(reader);
        List<Choice<String>> none = List.of();

        assertThat(questions.choose("Type", none, Optional.of("web"))).isEqualTo("web");
        assertThatThrownBy(() -> questions.choose("Type", none, Optional.empty()))
                .isInstanceOf(MissingAnswerException.class);
        assertThat(questions.chooseMany("Types", none, List.of())).isEmpty();

        assertThat(reader.selections).isZero();
    }

    @Test
    void aSecretThatCannotBeHiddenAsksItsPromptOnceAfterTheWarning() {
        // no hidden input in the reader, and a test has no terminal for the console: the input is read in clear
        ConsoleQuestions questions = answering("typed");

        assertThat(questions.askSecret("Password of 'admin'")).isEqualTo("typed");

        String shown = this.output.toString();
        assertThat(shown.split("\\? Password of 'admin': ", -1)).hasSize(2);
        assertThat(shown.lines().toList()).first().asString().startsWith("  Warning: this input cannot be hidden");
        assertThat(shown).endsWith("? Password of 'admin': ").doesNotContain("typed");
    }
}
