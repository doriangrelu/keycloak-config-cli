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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import io.github.doriangrelu.keycloak.config.infrastructure.source.FileLocations;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

class RealmFilesTest {

    @TempDir
    Path directory;

    @Test
    void aFileWithARealmKeyDeclaresARealm() {
        assertThat(RealmFiles.declaresRealm("a.yaml", "realm: shop\n")).isTrue();
        assertThat(RealmFiles.declaresRealm("a.yaml", "realm: \"{{env}}-shop\"\n"))
                .isTrue();
        assertThat(RealmFiles.declaresRealm("a.json", "{\"realm\": \"shop\"}")).isTrue();
    }

    @Test
    void aYamlWithAMustacheSectionDeclaresARealmFromItsText() {
        String content = "{{#flag}}\nenabled: true\n{{/flag}}\nrealm: shop\n";

        assertThat(RealmFiles.declaresRealm("a.yaml", content)).isTrue();
    }

    @Test
    void aJsonWithAMustacheSectionDeclaresARealmFromItsText() {
        String content = "{\n  \"realm\": \"shop\",\n  \"enabled\": {{flag}}\n}";

        assertThat(RealmFiles.declaresRealm("a.json", content)).isTrue();
    }

    @Test
    void aFileWithoutARealmKeyDeclaresNoRealm() {
        assertThat(RealmFiles.declaresRealm("kcc-targets.yaml", "targets:\n  local:\n    url: x\n"))
                .isFalse();
        assertThat(RealmFiles.declaresRealm("a.yaml", "clients: []\n")).isFalse();
        assertThat(RealmFiles.declaresRealm("a.json", "{\"clients\":[{\"realm\":\"x\"}]}"))
                .isFalse();
        assertThat(RealmFiles.declaresRealm("a.yaml", "")).isFalse();
    }

    @Test
    void aNestedRealmKeyInAnUnreadableYamlIsNotARealmKey() {
        String content = "{{#flag}}\nclients:\n  - realm: x\n{{/flag}}\n";

        assertThat(RealmFiles.declaresRealm("a.yaml", content)).isFalse();
    }

    @Test
    void theRealmFilesAreTheSortedDefinitionFilesThatDeclareARealm() throws IOException {
        Files.writeString(this.directory.resolve("20-clients.yaml"), "realm: shop\nclients: []\n");
        Files.writeString(this.directory.resolve("00-realm.yaml"), "realm: shop\n");
        Files.writeString(this.directory.resolve("kcc-targets.yaml"), "targets:\n  local:\n    url: x\n");
        Files.writeString(this.directory.resolve("notes.txt"), "realm: shop\n");

        assertThat(RealmFiles.realmFiles(this.directory))
                .extracting(file -> file.getFileName().toString())
                .containsExactly("00-realm.yaml", "20-clients.yaml");
    }

    @Test
    void aJsonIndentedWithFourSpacesAndMustacheDeclaresARealmFromItsText() {
        String content = "{\n    \"realm\": \"shop\",\n    \"enabled\": {{flag}}\n}";

        assertThat(RealmFiles.declaresRealm("a.json", content)).isTrue();
    }

    @Test
    void aJsonIndentedWithATabAndMustacheDeclaresARealmFromItsText() {
        String content = "{\n\t\"realm\": \"shop\",\n\t\"enabled\": {{flag}}\n}";

        assertThat(RealmFiles.declaresRealm("a.json", content)).isTrue();
    }

    @Test
    void aYamlWithATabBeforeTheColonAndMustacheDeclaresARealmFromItsText() {
        String content = "{{#flag}}\nenabled: true\n{{/flag}}\nrealm\t: shop\n";

        assertThat(RealmFiles.declaresRealm("a.yaml", content)).isTrue();
    }

    @Test
    void aHiddenFileIsNotARealmFile() throws IOException {
        Files.writeString(this.directory.resolve(".00-realm.yaml"), "realm: shop\n");

        assertThat(RealmFiles.realmFiles(this.directory)).isEmpty();
        assertThat(RealmFiles.holdsRealmFile(this.directory)).isFalse();
    }

    @Test
    void aDirectoryHoldsARealmFileWhenOneDeclaresARealm() throws IOException {
        Files.writeString(this.directory.resolve("kcc-targets.yaml"), "targets: {}\n");
        assertThat(RealmFiles.holdsRealmFile(this.directory)).isFalse();

        Files.writeString(this.directory.resolve("00-realm.yaml"), "realm: shop\n");
        assertThat(RealmFiles.holdsRealmFile(this.directory)).isTrue();
    }

    @Test
    void aDirectoryThatCannotBeListedHoldsNoRealmFile() {
        assertThat(RealmFiles.holdsRealmFile(this.directory.resolve("missing"))).isFalse();
    }

    @Test
    void aJsonWhoseRealmKeyIsOnTheOpeningLineDeclaresARealmFromItsText() {
        String content = "{\"realm\": \"shop\",\n \"enabled\": {{flag}}}\n";

        assertThat(RealmFiles.declaresRealm("a.json", content)).isTrue();
        assertThat(RealmFiles.declaresRealm("b.json", "{\"clients\":[{\"realm\": \"x\", \"a\": {{b}}}]}"))
                .isFalse();
    }

    private Path write(final String relative, final String content) throws IOException {
        Path file = this.directory.resolve(relative);
        Files.createDirectories(file.getParent());
        return Files.writeString(file, content);
    }

    @Test
    void readsTheFilesOfSubFoldersAtAnyDepth() throws IOException {
        write("00-realm.yaml", "realm: shop\n");
        write("clients/04-a.yaml", "realm: shop\n");
        write("idp/saml/06-b.yaml", "realm: shop\n");

        List<Path> files = RealmFiles.realmFiles(this.directory);

        assertThat(files)
                .extracting(file -> RealmFiles.relativeName(this.directory, file))
                .containsExactly("00-realm.yaml", "clients/04-a.yaml", "idp/saml/06-b.yaml");
    }

    @Test
    void skipsHiddenFilesAndFoldersAtAnyDepth() throws IOException {
        write("00-realm.yaml", "realm: shop\n");
        write(".git/x.yaml", "realm: shop\n");
        write("clients/.draft.yaml", "realm: shop\n");
        write(".idea/sub/y.yaml", "realm: shop\n");

        assertThat(RealmFiles.realmFiles(this.directory))
                .extracting(file -> RealmFiles.relativeName(this.directory, file))
                .containsExactly("00-realm.yaml");
    }

    @Test
    void skipsFilesWithoutRealmInSubFolders() throws IOException {
        write("00-realm.yaml", "realm: shop\n");
        write("clients/notes.yaml", "notes: x\n");

        assertThat(RealmFiles.realmFiles(this.directory))
                .extracting(file -> RealmFiles.relativeName(this.directory, file))
                .containsExactly("00-realm.yaml");
    }

    @Test
    void sortsLikeTheCommandLineImport() throws IOException {
        for (String name : List.of(
                "00-realm.yaml",
                "Zeta.yaml",
                "alpha/a.yaml",
                "équipe/b.yaml",
                "mes clients/c.yaml",
                "clients.yaml",
                "clients/d.yaml")) {
            write(name, "realm: shop\n");
        }

        // Same order, compared on decoded names relative to the folder: the URI prefix differs between the APIs
        String prefix = URLDecoder.decode(this.directory.toFile().toURI().toString(), StandardCharsets.UTF_8);
        List<String> expected = new FileLocations(new PathMatchingResourcePatternResolver(), List.of(), false)
                .read(List.of(this.directory.toUri() + "**/*")).stream()
                        .map(file -> URLDecoder.decode(file.name(), StandardCharsets.UTF_8))
                        .map(name -> name.substring(prefix.length()))
                        .toList();

        assertThat(RealmFiles.realmFiles(this.directory).stream()
                        .map(file -> RealmFiles.relativeName(this.directory, file))
                        .toList())
                .isEqualTo(expected);
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void doesNotWalkLinkedFolders(@TempDir final Path outside) throws IOException {
        Path other = Files.createDirectories(outside.resolve("other"));
        Files.writeString(other.resolve("x.yaml"), "realm: shop\n");
        Path linkedFile = Files.writeString(outside.resolve("f.yaml"), "realm: shop\n");
        write("00-realm.yaml", "realm: shop\n");
        Files.createSymbolicLink(this.directory.resolve("linked"), other);
        Files.createSymbolicLink(this.directory.resolve("l.yaml"), linkedFile);

        assertThat(RealmFiles.realmFiles(this.directory))
                .extracting(file -> RealmFiles.relativeName(this.directory, file))
                .containsExactly("00-realm.yaml", "l.yaml");
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void readsALinkedRealmFolder(@TempDir final Path outside) throws IOException {
        Path real = Files.createDirectories(outside.resolve("real"));
        Files.writeString(real.resolve("00-realm.yaml"), "realm: shop\n");
        Files.createDirectories(real.resolve("clients"));
        Files.writeString(real.resolve("clients/a.yaml"), "realm: shop\n");
        Path link = Files.createSymbolicLink(outside.resolve("link"), real);

        List<Path> files = RealmFiles.realmFiles(link);

        assertThat(files)
                .extracting(file -> RealmFiles.relativeName(link, file))
                .containsExactly("00-realm.yaml", "clients/a.yaml");
        assertThat(files).allMatch(file -> file.startsWith(link) && Files.isRegularFile(file));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void failsOnAnUnreadableSubFolder() throws IOException {
        assumeFalse("root".equals(System.getProperty("user.name")), "root reads any folder");
        write("00-realm.yaml", "realm: shop\n");
        Path locked = Files.createDirectories(this.directory.resolve("locked"));
        Files.writeString(locked.resolve("a.yaml"), "realm: shop\n");
        Files.setPosixFilePermissions(locked, PosixFilePermissions.fromString("---------"));
        try {
            assertThatThrownBy(() -> RealmFiles.realmFiles(this.directory)).isInstanceOf(UncheckedIOException.class);
        } finally {
            Files.setPosixFilePermissions(locked, PosixFilePermissions.fromString("rwx------"));
        }
    }

    @Test
    void holdsRealmFileOnlyLooksAtTheFirstLevel() throws IOException {
        write("sub/00-realm.yaml", "realm: shop\n");

        assertThat(RealmFiles.holdsRealmFile(this.directory)).isFalse();
    }
}
