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
import io.github.doriangrelu.keycloak.config.domain.definition.Target;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ElementRef;

/** The element to compare is not on one side: in the files of the realm, or on the target (exit code 2). */
public final class ElementNotFoundException extends ApplicationException {

    private ElementNotFoundException(final String message) {
        super(message);
    }

    /** The files of the folder do not hold the element. */
    public static ElementNotFoundException notInTheFiles(final ElementRef ref, final String folder) {
        return new ElementNotFoundException(ref.label() + " is not in the files of '" + folder + "'");
    }

    /** The files of the folder have no {@code realm} key: the realm to compare with is unknown. */
    public static ElementNotFoundException noRealmName(final String folder) {
        return new ElementNotFoundException("The files of '" + folder + "' name no realm: add the 'realm' key");
    }

    /** The realm of the target does not hold the element. */
    public static ElementNotFoundException notOn(final ElementRef ref, final Target target) {
        return new ElementNotFoundException(ref.label() + " is not on " + target.name()
                + ": it is only in the files; 'realm dry-run' shows what an import would create");
    }
}
