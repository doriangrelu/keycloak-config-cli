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

import io.github.doriangrelu.keycloak.config.application.common.ApplicationException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** The files of a realm folder declare more than one realm: a folder holds the files of one realm. */
public final class DifferentRealmsInFolderException extends ApplicationException {

    /**
     * @param folder the realm folder
     * @param filesByRealm the files that declare each value of {@code realm}, in the order the values appear
     */
    public DifferentRealmsInFolderException(final String folder, final Map<String, List<String>> filesByRealm) {
        super("The files of the realm folder '" + folder + "' declare different realms: "
                + filesByRealm.entrySet().stream()
                        .map(realm -> "'" + realm.getKey() + "' (" + String.join(", ", realm.getValue()) + ")")
                        .collect(Collectors.joining(", "))
                + ": keep the files of one realm per folder");
    }
}
