package io.github.doriangrelu.keycloak.config.infrastructure.source;

import java.util.AbstractMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The variables of a Mustache template, with default values written {@code {{name:default}}}.
 *
 * <p>A variable is looked up among the given variables, then in the environment as {@code KCC_VAR_<name>} (the name
 * as written, case included), then falls back to its default value. A name holding a colon is looked up by the part
 * before the colon; the part after it is the value when the variable is not defined. A name without a colon and without
 * a variable is not found: the template fails on it (ADR-007), rather than rendering an empty value.
 */
final class MustacheContextWithDefaults extends AbstractMap<String, Object> {

    private static final char DEFAULT_VALUE_SEPARATOR = ':';

    /** Same prefix as the shell's variable resolution (application.definition.ResolveVariables). */
    static final String ENVIRONMENT_PREFIX = "KCC_VAR_";

    private final Map<String, String> variables;
    private final Function<String, Optional<String>> environment;

    MustacheContextWithDefaults(final Map<String, String> variables) {
        this(variables, name -> Optional.empty());
    }

    MustacheContextWithDefaults(
            final Map<String, String> variables, final Function<String, Optional<String>> environment) {
        this.variables = Map.copyOf(Objects.requireNonNull(variables, "variables"));
        this.environment = Objects.requireNonNull(environment, "environment");
    }

    private Optional<String> defined(final String name) {
        String value = this.variables.get(name);
        if (value != null) {
            return Optional.of(value);
        }
        return this.environment.apply(ENVIRONMENT_PREFIX + name);
    }

    @Override
    public Object get(final Object key) {
        String name = String.valueOf(key);
        Optional<String> value = defined(name);
        if (value.isPresent()) {
            return value.get();
        }
        int separator = name.indexOf(DEFAULT_VALUE_SEPARATOR);
        if (separator < 0) {
            return null;
        }
        return defined(name.substring(0, separator)).orElse(name.substring(separator + 1));
    }

    @Override
    public boolean containsKey(final Object key) {
        String name = String.valueOf(key);
        return defined(name).isPresent() || name.indexOf(DEFAULT_VALUE_SEPARATOR) >= 0;
    }

    @Override
    public Set<Entry<String, Object>> entrySet() {
        return this.variables.entrySet().stream()
                .map(entry -> new SimpleImmutableEntry<String, Object>(entry.getKey(), entry.getValue()))
                .collect(Collectors.toUnmodifiableSet());
    }
}
