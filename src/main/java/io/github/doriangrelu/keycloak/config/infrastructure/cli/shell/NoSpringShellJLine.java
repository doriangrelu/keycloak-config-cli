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

import org.springframework.boot.autoconfigure.AutoConfigurationImportFilter;
import org.springframework.boot.autoconfigure.AutoConfigurationMetadata;

/**
 * Keeps Spring Shell's JLine auto-configuration out of every context, however it is imported (the application, or a
 * test importing {@code SpringShellAutoConfiguration}): it would open a system terminal in every run and replace the
 * runners. The shell opens its own terminal for an interactive session only (US-011-02).
 */
public class NoSpringShellJLine implements AutoConfigurationImportFilter {

    private static final String JLINE_AUTO_CONFIGURATION =
            "org.springframework.shell.core.autoconfigure.JLineShellAutoConfiguration";

    @Override
    public boolean[] match(String[] autoConfigurationClasses, AutoConfigurationMetadata metadata) {
        boolean[] matches = new boolean[autoConfigurationClasses.length];
        for (int i = 0; i < matches.length; i++) {
            matches[i] = !JLINE_AUTO_CONFIGURATION.equals(autoConfigurationClasses[i]);
        }
        return matches;
    }
}
