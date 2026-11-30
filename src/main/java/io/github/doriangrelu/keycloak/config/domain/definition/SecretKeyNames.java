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

package io.github.doriangrelu.keycloak.config.domain.definition;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** The names of the keys that hold a secret, the rule {@code realm extract} turns into variables. */
public final class SecretKeyNames {

    /** How the name of a key holding a secret ends, once lower-cased and without separators. */
    private static final List<String> SECRET_ENDINGS = List.of("secret", "password", "privatekey", "apikey");

    private SecretKeyNames() {}

    /**
     * Whether the name of a key tells a secret: it ends with secret, password, private key or API key ({@code
     * authTokenClientSecret}, {@code api.key}, {@code saml.signing.private.key}), unlike a setting about one ({@code
     * require.password.update.after.registration}).
     */
    public static boolean isSecretKey(final String key) {
        String name =
                Objects.requireNonNull(key, "key").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return SECRET_ENDINGS.stream().anyMatch(name::endsWith);
    }
}
