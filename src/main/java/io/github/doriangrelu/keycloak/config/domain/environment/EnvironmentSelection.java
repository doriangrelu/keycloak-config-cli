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

package io.github.doriangrelu.keycloak.config.domain.environment;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The environment an import is run for, and the rule that decides which files it reads.
 *
 * <p>A file is meant for an environment when its name ends with {@code .<environment>.<extension>}, for example
 * {@code 09-clients.qua.json}. A file without environment is read for every environment. See ADR-012.
 *
 * @param environment the selected environment, never blank
 */
public record EnvironmentSelection(String environment) {

    private static final List<String> EXTENSIONS = List.of(".json", ".yaml", ".yml");

    public EnvironmentSelection {
        if (environment == null || environment.isBlank()) {
            throw new IllegalArgumentException("The environment must not be blank");
        }
    }

    /**
     * The environment a file is meant for.
     *
     * @param fileName a simple name, a path or a URI: the name is what follows the last slash or backslash
     * @return the environment as written in the name, empty when the file is not tied to one
     */
    public static Optional<String> environmentOf(String fileName) {
        String name = simpleName(fileName);
        String lower = name.toLowerCase(Locale.ROOT);
        for (String extension : EXTENSIONS) {
            if (lower.endsWith(extension)) {
                String base = name.substring(0, name.length() - extension.length());
                int dot = base.lastIndexOf('.');
                if (dot > 0 && dot < base.length() - 1) {
                    return Optional.of(base.substring(dot + 1));
                }
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    /** Whether the file is read: it has no environment, or the selected one. */
    public boolean retains(String fileName) {
        return environmentOf(fileName).map(environment::equals).orElse(true);
    }

    /**
     * The message that explains why a file is skipped.
     *
     * @throws IllegalArgumentException when the file is retained
     */
    public String skippedMessage(String fileName) {
        return skippedMessage(fileName, simpleName(fileName));
    }

    /**
     * The message that explains why a file is skipped, the file shown under another name, such as its path in the
     * realm folder.
     *
     * @param fileName the file, whose environment is read from its name
     * @param shownName the name the message gives
     * @throws IllegalArgumentException when the file is retained
     */
    public String skippedMessage(String fileName, String shownName) {
        String fileEnvironment = environmentOf(fileName)
                .filter(candidate -> !candidate.equals(environment))
                .orElseThrow(
                        () -> new IllegalArgumentException("The file is retained, it is not skipped: " + fileName));
        return "Skipped for environment '" + environment + "': " + shownName + " (environment '" + fileEnvironment
                + "')";
    }

    private static String simpleName(String fileName) {
        // The query and the fragment go first: they may contain a slash.
        String path = fileName;
        for (char delimiter : new char[] {'?', '#'}) {
            int cut = path.indexOf(delimiter);
            if (cut >= 0) {
                path = path.substring(0, cut);
            }
        }
        int separator = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
        String name = path.substring(separator + 1);
        try {
            // A plus sign is a literal character in a URI path, not an encoded space.
            return URLDecoder.decode(name.replace("+", "%2B"), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException malformedEscape) {
            return name;
        }
    }
}
