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
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The files of a realm folder and of its sub-folders: the definition files that declare a {@code realm} at their
 * first level. A file that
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

    /**
     * The realm files of the directory and of all its sub-folders, absolute paths, in the order of the command-line
     * import (by URI). Hidden files and folders are ignored at any depth; a linked folder is not walked, a linked file
     * is read. A folder that cannot be read fails the read: skipping its files would delete their resources.
     */
    static List<Path> realmFiles(final Path directory) {
        List<Path> found = new ArrayList<>();
        try {
            // A realm folder that is a link is read (only linked sub-folders are not walked), so walk its target
            Path root = directory.toRealPath();
            Files.walkFileTree(root, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(final Path dir, final BasicFileAttributes attrs) {
                    return !dir.equals(root) && isHidden(dir) ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(final Path file, final BasicFileAttributes attrs) {
                    if (isCandidate(file) && declaresRealm(file)) {
                        found.add(directory.resolve(root.relativize(file)));
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(final Path file, final IOException exception) {
                    throw new UncheckedIOException(exception);
                }
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        // The key Spring gives a file found by a pattern (File.toURI, not Path.toUri: it encodes non-ASCII names
        // differently)
        found.sort(Comparator.comparing(file -> file.toFile().toURI().toString()));
        return List.copyOf(found);
    }

    /** The name of a file of a realm folder: its path relative to the folder, segments joined by {@code /}. */
    static String relativeName(final Path directory, final Path file) {
        Path relative = directory.relativize(file);
        List<String> segments = new ArrayList<>();
        relative.forEach(segment -> segments.add(segment.toString()));
        return String.join("/", segments);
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
        return files.filter(RealmFiles::isCandidate).sorted();
    }

    private static boolean isCandidate(final Path file) {
        return Files.isRegularFile(file)
                && DefinitionFormat.ofFileName(file.getFileName().toString()).isPresent()
                && !isHidden(file);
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
