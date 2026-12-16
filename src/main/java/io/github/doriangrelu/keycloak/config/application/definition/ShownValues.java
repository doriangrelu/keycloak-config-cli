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

import io.github.doriangrelu.keycloak.config.domain.definition.SecretKeyNames;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import io.github.doriangrelu.keycloak.config.domain.definition.WrittenValue;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The values shown to the user: a key that holds a secret shows its value only when it is a placeholder, the value
 * written as it is never leaves the files.
 */
public final class ShownValues {

    /** What stands for a secret written as it is. */
    public static final String HIDDEN = "(hidden)";

    private ShownValues() {}

    /**
     * The value of a key as it may be shown: when the last segment of the key tells a secret or a token ({@link
     * SecretKeyNames#isSecretKey}), each text that is no placeholder is replaced by {@link #HIDDEN}; inside a list of
     * objects, the same goes for every value under a key that tells a secret, at any depth.
     */
    public static WrittenValue masked(final KeyPath key, final WrittenValue value) {
        boolean secret = tellsASecret(key.segments().getLast());
        return switch (value) {
            case WrittenValue.Text text -> new WrittenValue.Text(secret ? masked(text.raw()) : text.raw());
            case WrittenValue.Texts texts ->
                new WrittenValue.Texts(
                        secret ? texts.raws().stream().map(ShownValues::masked).toList() : texts.raws());
            case WrittenValue.Items items ->
                new WrittenValue.Items(
                        items.items().stream().map(item -> masked(item, secret)).toList());
        };
    }

    /**
     * A text written under a key, as it may be shown: {@link #HIDDEN} when the key tells a secret, as {@link #masked}
     * tells it, or lies under {@code credentials}, unless the text is a placeholder.
     */
    public static String shownText(final KeyPath key, final String raw) {
        boolean secret = tellsASecret(key.segments().getLast())
                || key.segments().stream().anyMatch(ShownValues::isCredentials);
        return secret ? masked(raw) : raw;
    }

    private static boolean isCredentials(final String segment) {
        return segment.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "").equals("credentials");
    }

    private static String masked(final String raw) {
        return new TemplatedValue(raw).isFullyVariable() ? raw : HIDDEN;
    }

    /**
     * A secret by {@link SecretKeyNames#isSecretKey}, a key whose name ends with token or credential
     * ({@code bindCredential}), or a {@code credentials} list, whose values are all hidden.
     */
    private static boolean tellsASecret(final String key) {
        String name = key.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return SecretKeyNames.isSecretKey(key)
                || name.endsWith("token")
                || name.endsWith("credential")
                || name.equals("credentials");
    }

    private static Object masked(final Object value, final boolean secret) {
        if (value instanceof Map<?, ?> map) {
            Map<Object, Object> shown = new LinkedHashMap<>();
            map.forEach((name, inner) -> shown.put(name, masked(inner, secret || tellsASecret(String.valueOf(name)))));
            return shown;
        }
        if (value instanceof List<?> list) {
            return list.stream().map(inner -> masked(inner, secret)).toList();
        }
        if (value == null || !secret) {
            return value;
        }
        return masked(String.valueOf(value));
    }
}
