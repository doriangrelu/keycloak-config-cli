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

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The default role of a realm as the shell writes it: {@code default-roles-<realm>} without {@code offline_access}
 * and {@code uma_authorization}, which the reference realm gives to every user.
 *
 * @param name the name of the role
 * @param realmComposites the realm roles it composes
 * @param clientComposites the client roles it composes, by client
 */
public record DefaultRole(String name, List<String> realmComposites, Map<String, List<String>> clientComposites) {

    private static final String PREFIX = "default-roles-";

    public DefaultRole {
        realmComposites = List.copyOf(realmComposites);
        Map<String, List<String>> copy = new LinkedHashMap<>();
        clientComposites.forEach((client, roles) -> copy.put(client, List.copyOf(roles)));
        clientComposites = Collections.unmodifiableMap(copy);
    }

    /** The name Keycloak gives to the default role of a realm: lowercase, whatever the case of the realm name. */
    public static String nameOf(final String realm) {
        return PREFIX + realm.toLowerCase(Locale.ROOT);
    }

    /** The default role of a realm without the roles that open offline tokens and UMA to every user. */
    public static DefaultRole hardened(final String realm) {
        return new DefaultRole(nameOf(realm), List.of(), Map.of("account", List.of("view-profile", "manage-account")));
    }
}
