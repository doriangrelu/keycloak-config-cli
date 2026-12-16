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

import static org.assertj.core.api.Assertions.assertThat;

import io.github.doriangrelu.keycloak.config.application.importation.ImportFile;
import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Removal;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import io.github.doriangrelu.keycloak.config.domain.environment.EnvironmentSelection;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RealmImportFilesWithoutTest {

    @TempDir
    Path root;

    private Path folder;
    private RealmDefinitionFiles files;

    @BeforeEach
    void setUp() throws IOException {
        this.folder = Files.createDirectories(this.root.resolve("one").resolve("master"));
        this.files = new RealmDefinitionFiles(this.root.resolve("one"));
        write("00-realm.yaml", "realm: master\nenabled: true\ndefaultGroups:\n  - /staff\n");
        write("20-clients.yaml", "realm: master\nclients:\n  - clientId: \"{{prefix}}-web\"\n  - clientId: api\n");
        write("20-clients.qua.yaml", "realm: master\nclients:\n  - clientId: qua-only\n");
        write("20-clients.qa.yaml", "realm: master\nclients:\n  - clientId: \"{{qaOnly}}\"\n");
    }

    private void write(final String name, final String content) throws IOException {
        Files.writeString(this.folder.resolve(name), content);
    }

    private static String simpleName(final ImportFile file) {
        return Path.of(URI.create(file.name())).getFileName().toString();
    }

    private static List<String> view(final List<ImportFile> files) {
        return files.stream()
                .map(file -> simpleName(file) + "\n" + file.content())
                .toList();
    }

    private static ImportFile named(final List<ImportFile> files, final String name) {
        return files.stream()
                .filter(file -> simpleName(file).equals(name))
                .findFirst()
                .orElseThrow();
    }

    private Origin client(final String file, final int index) {
        TreeObject client = DocumentTrees.parse(file, RealmDefinitionFiles.readFile(this.folder.resolve(file)))
                .root()
                .objects("clients")
                .get(index);
        return new Origin(file, client.line(), client.column());
    }

    private List<Removal> removals() {
        return List.of(
                new Removal.Entry(client("20-clients.yaml", 1)),
                new Removal.Entry(client("20-clients.qua.yaml", 0)),
                new Removal.Value("00-realm.yaml", Optional.empty(), new KeyPath(List.of("defaultGroups")), "/staff"));
    }

    @Test
    void theFilesAreReadWithoutTheRemovedElementsAndRendered() {
        List<ImportFile> read = this.files.importFilesWithout(
                "master", removals(), Map.of("prefix", "acme"), Optional.of(new EnvironmentSelection("qua")));

        assertThat(read)
                .extracting(RealmImportFilesWithoutTest::simpleName)
                .containsExactly("00-realm.yaml", "20-clients.qua.yaml", "20-clients.yaml");
        assertThat(named(read, "20-clients.yaml").content())
                .contains("acme-web")
                .doesNotContain("api")
                .doesNotContain("{{");
        assertThat(named(read, "20-clients.qua.yaml").content()).doesNotContain("qua-only");
        assertThat(named(read, "00-realm.yaml").content()).doesNotContain("/staff");
    }

    @Test
    void nothingIsWritten() throws IOException {
        FileTime past = FileTime.fromMillis(1_000_000_000L);
        try (Stream<Path> children = Files.list(this.folder)) {
            for (Path file : children.toList()) {
                Files.setLastModifiedTime(file, past);
            }
        }
        Map<String, String> before = this.files.sources("master");

        this.files.importFilesWithout("master", removals(), Map.of("prefix", "acme", "qaOnly", "x"), Optional.empty());

        assertThat(this.files.sources("master")).isEqualTo(before);
        try (Stream<Path> children = Files.list(this.folder)) {
            for (Path file : children.toList()) {
                assertThat(Files.getLastModifiedTime(file)).isEqualTo(past);
            }
        }
    }

    @Test
    void theContentIsWhatRemoveWrites() throws IOException {
        Optional<EnvironmentSelection> selection = Optional.of(new EnvironmentSelection("qua"));
        List<ImportFile> predicted =
                this.files.importFilesWithout("master", removals(), Map.of("prefix", "acme"), selection);

        Path copyRoot = this.root.resolve("copy");
        Path copy = Files.createDirectories(copyRoot.resolve("master"));
        try (Stream<Path> children = Files.list(this.folder)) {
            for (Path file : children.toList()) {
                Files.copy(file, copy.resolve(file.getFileName()));
            }
        }
        RealmDefinitionFiles other = new RealmDefinitionFiles(copyRoot);
        other.remove("master", removals());
        List<ImportFile> actual = other.importFiles("master", Map.of("prefix", "acme"), selection);

        assertThat(view(predicted)).isEqualTo(view(actual));
    }

    @Test
    void withoutRemovalTheFilesAreThoseOfTheImport() {
        Map<String, String> values = Map.of("prefix", "acme", "qaOnly", "x");

        assertThat(view(this.files.importFilesWithout("master", List.of(), values, Optional.empty())))
                .isEqualTo(view(this.files.importFiles("master", values)));
    }
}
