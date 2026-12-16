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

/**
 * The files of the realm changed between the plan shown and its writing, such as an edit elsewhere before the answer:
 * the plan no longer names what is written there. Nothing is written (exit code 2).
 */
public final class RealmFilesChangedException extends ApplicationException {

    public RealmFilesChangedException(final String folder) {
        super("The files of realm '" + folder + "' changed since the plan was shown: nothing written, run the command"
                + " again.");
    }
}
