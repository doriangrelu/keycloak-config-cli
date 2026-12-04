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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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
}
