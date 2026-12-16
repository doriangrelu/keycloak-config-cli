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

import java.util.Objects;

/** Where keys are written in the definition files of a realm: an element by its position, or the realm in a file. */
public sealed interface KeyTarget {

    /** The file written. */
    String file();

    /**
     * An element: the object written at a position.
     *
     * @param origin where the element is written
     */
    record Element(Origin origin) implements KeyTarget {

        public Element {
            Objects.requireNonNull(origin, "origin");
        }

        @Override
        public String file() {
            return this.origin.file();
        }
    }

    /**
     * The realm: the top level of a file.
     *
     * @param file the name of the file in the folder of the realm
     */
    record Realm(String file) implements KeyTarget {

        public Realm {
            Objects.requireNonNull(file, "file");
        }
    }
}
