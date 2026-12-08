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

/** The Keycloak of a target has no realm of this name (exit code 4, ADR-005). */
public final class RealmNotFoundOnTargetException extends ApplicationException {

    public RealmNotFoundOnTargetException(final String realm, final Target target) {
        this(realm, target, "check the 'realm' key of the files, or run 'realm import' to create it");
    }

    private RealmNotFoundOnTargetException(final String realm, final Target target, final String hint) {
        super("Realm '" + realm + "' not found on " + target.name() + ": " + hint);
    }

    /** The realm asked to be extracted is not there: no file is involved, the name is what to check. */
    public static RealmNotFoundOnTargetException duringExtraction(final String realm, final Target target) {
        return new RealmNotFoundOnTargetException(
                realm, target, "check the name of the realm in the Keycloak console of the target");
    }
}
