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

package io.github.doriangrelu.keycloak.config.application.definition;

import io.github.doriangrelu.keycloak.config.application.definition.port.Questions;
import io.github.doriangrelu.keycloak.config.domain.definition.ElementDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.VariableUse;
import io.github.doriangrelu.keycloak.config.domain.environment.EnvironmentSelection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Finds the value of each variable of a realm for an import. A variable takes, in this order: the value given with
 * the command, the value the session remembers, the environment variable {@code KCC_VAR_<name>}, the default value
 * of its placeholder, then the answer to a question.
 */
public final class ResolveVariables {

    /** Prefix of the environment variables giving a variable its value, shared with the import. */
    public static final String ENVIRONMENT_PREFIX = "KCC_VAR_";

    private final ListVariables variables;
    private final Function<String, Optional<String>> environment;
    private final Questions questions;
    private final Optional<String> environmentVariable;

    public ResolveVariables(
            final ListVariables variables,
            final Function<String, Optional<String>> environment,
            final Questions questions) {
        this(variables, environment, questions, Optional.empty());
    }

    /**
     * @param environmentVariable the variable whose value is the environment of the import, when one is configured
     */
    public ResolveVariables(
            final ListVariables variables,
            final Function<String, Optional<String>> environment,
            final Questions questions,
            final Optional<String> environmentVariable) {
        this.variables = Objects.requireNonNull(variables, "variables");
        this.environment = Objects.requireNonNull(environment, "environment");
        this.questions = Objects.requireNonNull(questions, "questions");
        this.environmentVariable = Objects.requireNonNull(environmentVariable, "environmentVariable");
    }

    /**
     * Reads the {@code --var name=value} options.
     *
     * @throws InvalidVariableOptionException when an option has no name or no equal sign
     */
    public static Map<String, String> parseVars(final List<String> options) {
        Map<String, String> values = new LinkedHashMap<>();
        for (String option : options) {
            int equal = option.indexOf('=');
            String name = equal < 0 ? option : option.substring(0, equal);
            if (equal < 0 || name.isBlank()) {
                throw new InvalidVariableOptionException();
            }
            values.put(name, option.substring(equal + 1));
        }
        return values;
    }

    /**
     * @param given the values given with the command
     * @param remembered the values of the session; the given values and the answers are added to it
     * @return the value of each variable that has one besides its default value, which rendering applies
     * @throws MissingVariableException when a variable has no value and no answer can be asked
     * @throws UnknownRealmFolderException when the folder is not a realm
     */
    public Map<String, String> resolve(
            final String folder, final Map<String, String> given, final VariableValues remembered) {
        return resolve(folder, given, remembered, Optional.empty());
    }

    /**
     * Like {@link #resolve(String, Map, VariableValues)}, for the variables of the files the selection retains only.
     */
    public Map<String, String> resolve(
            final String folder,
            final Map<String, String> command,
            final VariableValues remembered,
            final Optional<EnvironmentSelection> selection) {
        Map<String, String> given = withoutBlankEnvironment(command);
        List<VariableUse> uses = this.variables.list(folder, retained(selection));
        given.forEach(remembered::remember);
        Map<String, String> values = new LinkedHashMap<>();
        for (VariableUse use : uses) {
            valueOf(use, given, remembered).ifPresent(value -> values.put(use.name(), value));
        }
        return values;
    }

    /**
     * The value of each variable that has one, from the session and the environment only: nothing is asked, nothing
     * is remembered.
     *
     * @throws MissingVariableException for the first variable that has no value and no default value
     * @throws UnknownRealmFolderException when the folder is not a realm
     */
    public Map<String, String> resolveKnown(final String folder, final VariableValues remembered) {
        return known(this.variables.list(folder), remembered);
    }

    /**
     * The value of each variable that has one, in the order of {@link #resolve}, without its question: a variable
     * without value is left out, and its placeholders render their default value, if any. Nothing is asked, nothing
     * is remembered, nothing fails for a missing value.
     *
     * @param given the values given with the command, first
     * @param remembered the values of the session, read only
     * @throws UnknownRealmFolderException when the folder is not a realm
     */
    public Map<String, String> resolveWithoutQuestion(
            final String folder, final Map<String, String> command, final VariableValues remembered) {
        Map<String, String> given = withoutBlankEnvironment(command);
        Map<String, String> values = new LinkedHashMap<>();
        for (VariableUse use : this.variables.list(folder)) {
            String name = use.name();
            Optional.ofNullable(given.get(name))
                    .or(() -> remembered.get(name))
                    .or(() -> this.environment.apply(ENVIRONMENT_PREFIX + name))
                    .ifPresent(value -> values.put(name, value));
        }
        return values;
    }

    /**
     * Like {@link #resolveKnown(String, VariableValues)}, for the files of the realm once the element is written in
     * its file: the variables the element brings are resolved too.
     *
     * @throws MissingVariableException for the first variable that has no value and no default value
     * @throws UnknownRealmFolderException when the folder is not a realm
     */
    public Map<String, String> resolveKnown(
            final String folder, final ElementDefinition element, final VariableValues remembered) {
        return resolveKnown(folder, element, remembered, Optional.empty());
    }

    /** Like {@link #resolveKnown(String, ElementDefinition, VariableValues)}, for the files the selection retains. */
    public Map<String, String> resolveKnown(
            final String folder,
            final ElementDefinition element,
            final VariableValues remembered,
            final Optional<EnvironmentSelection> selection) {
        return known(this.variables.listWith(folder, element, retained(selection)), remembered);
    }

    /**
     * The environment of the import: the value of the configured variable, from the command, the session, then
     * {@code KCC_VAR_<name>}, then the answer to a question; the default value of a placeholder never counts. The
     * given values and the answer are remembered by the session.
     *
     * @return empty when no environment variable is configured
     * @throws MissingVariableException when there is no value and no answer can be asked
     */
    public Optional<EnvironmentSelection> selection(
            final Map<String, String> command, final VariableValues remembered) {
        Map<String, String> given = withoutBlankEnvironment(command);
        given.forEach(remembered::remember);
        return this.environmentVariable.map(name -> {
            Optional<String> value = notBlank(Optional.ofNullable(given.get(name)))
                    .or(() -> notBlank(remembered.get(name)))
                    .or(() -> notBlank(this.environment.apply(ENVIRONMENT_PREFIX + name)));
            if (value.isPresent()) {
                return new EnvironmentSelection(value.get());
            }
            String answer = answer(name);
            if (answer.isBlank()) {
                throw new MissingVariableException(name);
            }
            remembered.remember(name, answer);
            return new EnvironmentSelection(answer);
        });
    }

    /**
     * The environment of the import from the session and {@code KCC_VAR_<name>} only: nothing is asked, nothing is
     * remembered. A blank value is no value.
     *
     * @return empty when no environment variable is configured
     * @throws MissingVariableException when the environment has no known value
     */
    public Optional<EnvironmentSelection> knownSelection(final VariableValues remembered) {
        return this.environmentVariable.map(name -> new EnvironmentSelection(notBlank(remembered.get(name))
                .or(() -> notBlank(this.environment.apply(ENVIRONMENT_PREFIX + name)))
                .orElseThrow(() -> new MissingVariableException(name))));
    }

    /** The values given with the command, the blank one of the environment variable left out: it is no value. */
    private Map<String, String> withoutBlankEnvironment(final Map<String, String> given) {
        if (this.environmentVariable.isEmpty()) {
            return given;
        }
        Map<String, String> kept = new LinkedHashMap<>(given);
        kept.entrySet()
                .removeIf(entry -> entry.getKey().equals(this.environmentVariable.get())
                        && entry.getValue().isBlank());
        return kept;
    }

    private static Optional<String> notBlank(final Optional<String> value) {
        return value.filter(text -> !text.isBlank());
    }

    private static Predicate<String> retained(final Optional<EnvironmentSelection> selection) {
        return name -> selection.map(chosen -> chosen.retains(name)).orElse(true);
    }

    private Map<String, String> known(final List<VariableUse> uses, final VariableValues remembered) {
        Map<String, String> values = new LinkedHashMap<>();
        for (VariableUse use : uses) {
            String name = use.name();
            Optional<String> value = remembered.get(name).or(() -> this.environment.apply(ENVIRONMENT_PREFIX + name));
            if (value.isEmpty() && use.usedWithoutDefault()) {
                throw new MissingVariableException(name);
            }
            value.ifPresent(known -> values.put(name, known));
        }
        return values;
    }

    private Optional<String> valueOf(
            final VariableUse use, final Map<String, String> given, final VariableValues remembered) {
        String name = use.name();
        Optional<String> value = Optional.ofNullable(given.get(name))
                .or(() -> remembered.get(name))
                .or(() -> this.environment.apply(ENVIRONMENT_PREFIX + name));
        // a variable with a default value in every placeholder needs none; one placeholder without a default is
        // enough to need a value, which then applies to every placeholder
        if (value.isPresent() || !use.usedWithoutDefault()) {
            return value;
        }
        String answer = answer(name);
        remembered.remember(name, answer);
        return Optional.of(answer);
    }

    private String answer(final String name) {
        String question = "Value of '" + name + "'";
        try {
            return isSecret(name) ? this.questions.askSecret(question) : this.questions.ask(question, Optional.empty());
        } catch (MissingAnswerException e) {
            throw new MissingVariableException(name);
        }
    }

    private static boolean isSecret(final String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.contains("secret") || lower.contains("password");
    }
}
