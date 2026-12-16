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
import java.util.Objects;

/** A value as written in a file, kept as written: no placeholder is rendered. */
public sealed interface WrittenValue {

    /**
     * A single text, number or boolean, as written.
     *
     * @param raw the text
     */
    record Text(String raw) implements WrittenValue {
        public Text {
            Objects.requireNonNull(raw, "raw");
        }
    }

    /**
     * A list of texts.
     *
     * @param raws the texts, in order
     */
    record Texts(List<String> raws) implements WrittenValue {
        public Texts {
            raws = List.copyOf(raws);
        }
    }

    /**
     * A list of objects, with simple Java values: maps, lists, texts, numbers, booleans, null.
     *
     * @param items the items, in order
     */
    record Items(List<Object> items) implements WrittenValue {
        public Items {
            items = List.copyOf(items);
        }
    }
}
