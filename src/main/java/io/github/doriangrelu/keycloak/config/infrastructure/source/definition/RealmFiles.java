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

package io.github.doriangrelu.keycloak.config.infrastructure.source.definition;

import io.github.doriangrelu.keycloak.config.domain.definition.DefinitionFormat;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The files of a realm folder: the definition files that declare a {@code realm} at their first level. A file that
 * does not, such as the targets file of the shell, belongs to no realm and is never read as one (ADR-013).
 */
final class RealmFiles {

    private static final Pattern YAML_REALM = Pattern.compile("(?m)^realm[ \t]*:");
    private static final Pattern JSON_REALM =
            Pattern.compile("(?m)^[ \t]*\"realm\"[ \t]*:|\\A\\s*\\{\\s*\"realm\"\\s*:");

    private RealmFiles() {}

    /**
     * Whether the file declares a realm. The document is read before rendering; when it cannot be read (Mustache
     * sections, an unquoted placeholder), its text is searched for a first-level {@code realm} key instead.
     */
    static boolean declaresRealm(final String fileName, final String content) {
        try {
            return DocumentTrees.parse(fileName, content).root().has("realm");
        } catch (RuntimeException e) {
            boolean yaml = DefinitionFormat.ofFileName(fileName)
                    .map(format -> format == DefinitionFormat.YAML)
                    .orElse(false);
            return (yaml ? YAML_REALM : JSON_REALM).matcher(content).find();
        }
    }

    /** The definition files of the directory that declare a realm, sorted by name; hidden files are ignored. */
    static List<Path> realmFiles(final Path directory) {
        try (Stream<Path> files = Files.list(directory)) {
            return candidates(files).filter(RealmFiles::declaresRealm).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Whether the directory holds a realm file: it stops at the first one. A directory that cannot be listed holds none,
     * so that a folder of another use (a volume owned by another user) never stops the shell.
     */
    static boolean holdsRealmFile(final Path directory) {
        try (Stream<Path> files = Files.list(directory)) {
            return candidates(files).anyMatch(RealmFiles::declaresRealm);
        } catch (IOException | UncheckedIOException | SecurityException e) {
            return false;
        }
    }

    /** The definition files, hidden ones left out as the import does, by name. */
    private static Stream<Path> candidates(final Stream<Path> files) {
        return files.filter(Files::isRegularFile)
                .filter(file -> DefinitionFormat.ofFileName(file.getFileName().toString())
                        .isPresent())
                .filter(file -> !isHidden(file))
                .sorted();
    }

    private static boolean isHidden(final Path file) {
        try {
            return file.getFileName().toString().startsWith(".") || Files.isHidden(file);
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean declaresRealm(final Path file) {
        try {
            return declaresRealm(file.getFileName().toString(), Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException e) {
            // Kept as a realm file: the read of the realm reports it
            return true;
        }
    }
}
