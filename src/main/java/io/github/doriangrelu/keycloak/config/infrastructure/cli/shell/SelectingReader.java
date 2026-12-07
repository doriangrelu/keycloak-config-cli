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

package io.github.doriangrelu.keycloak.config.infrastructure.cli.shell;

import java.util.List;
import java.util.Set;
import org.springframework.shell.core.InputReader;

/**
 * A reader that can also let the user choose in a list with the arrow keys (US-011-02). Both choices throw
 * {@link CommandCancelledException} when the user abandons the command.
 */
interface SelectingReader extends InputReader {

    /** The index of the chosen option; the cursor starts on {@code start}. */
    int selectOne(String question, List<SelectorOption> options, int start);

    /** The indexes of the checked options; {@code checked} are checked at the start. */
    Set<Integer> selectMany(String question, List<SelectorOption> options, Set<Integer> checked);
}
