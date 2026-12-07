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

import io.github.doriangrelu.keycloak.config.application.definition.DifferentRealmsInFolderException;
import io.github.doriangrelu.keycloak.config.application.definition.SingleRealmFolderException;
import io.github.doriangrelu.keycloak.config.domain.definition.ApplicationType;
import io.github.doriangrelu.keycloak.config.domain.definition.ClientDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.Defined;
import io.github.doriangrelu.keycloak.config.domain.definition.DefinitionFormat;
import io.github.doriangrelu.keycloak.config.domain.definition.ElementType;
import io.github.doriangrelu.keycloak.config.domain.definition.GroupDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.RealmDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.RoleDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.ElementKeys;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RealmDefinitionFilesTest {

    private final RealmDefinitionFiles files =
            new RealmDefinitionFiles(Path.of("src/test/resources/definition/realms"));

    private RealmDefinition load(final String folder) {
        return this.files.load(folder).orElseThrow();
    }

    @Test
    void theFoldersOfTheRootAreTheRealms() {
        assertThat(this.files.folders()).containsExactly("broken", "split");
        assertThat(this.files.load("nope")).isEmpty();
    }

    @Test
    void aRealmSplitByTypeIsReadAsOneRealm() {
        RealmDefinition realm = load("split");

        assertThat(realm.realm()).map(TemplatedValue::raw).contains("{{env}}-mon-realm");
        assertThat(realm.isReadOnly()).isFalse();
        assertThat(realm.declaredTypes())
                .containsExactlyInAnyOrder(ElementType.CLIENT, ElementType.ROLE, ElementType.GROUP);
        assertThat(realm.declaresRealmRoles()).isTrue();
        assertThat(realm.declaredRoleClients()).containsExactly("frontend");
        assertThat(realm.clients())
                .extracting(
                        client -> client.definition().clientId().raw(),
                        client -> client.definition().applicationType())
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("frontend", ApplicationType.SPA),
                        org.assertj.core.groups.Tuple.tuple("batch", ApplicationType.SERVICE),
                        org.assertj.core.groups.Tuple.tuple("legacy", ApplicationType.CUSTOM));
        Defined<ClientDefinition> frontend = realm.client("frontend").orElseThrow();
        assertThat(frontend.origin().file()).isEqualTo("20-clients.yaml");
        assertThat(frontend.origin().line()).isEqualTo(3);
        assertThat(frontend.definition().redirectUris()).containsExactly(TemplatedValue.of("{{appUrl}}/*"));
    }

    @Test
    void realmAndClientRolesAreRead() {
        assertThat(load("split").roles())
                .extracting(Defined::definition)
                .containsExactly(
                        new RoleDefinition(
                                TemplatedValue.of("reader"),
                                Optional.empty(),
                                Optional.of(TemplatedValue.of("Reads everything"))),
                        new RoleDefinition(
                                TemplatedValue.of("viewer"),
                                Optional.of(TemplatedValue.of("frontend")),
                                Optional.empty()));
    }

    @Test
    void subGroupsAreReadAsPathsParentsFirst() {
        assertThat(load("split").groups())
                .extracting(Defined::definition)
                .containsExactly(
                        new GroupDefinition("/team", TemplatedValue.of("team"), Set.of("reader"), Map.of()),
                        new GroupDefinition(
                                "/team/devs",
                                TemplatedValue.of("devs"),
                                Set.of(),
                                Map.of("frontend", Set.of("viewer"))));
        assertThat(load("split").groups().get(1).origin().file()).isEqualTo("40-groups.json");
    }

    @Test
    void anUnreadableFileMakesTheRealmReadOnly() {
        RealmDefinition realm = load("broken");

        assertThat(realm.isReadOnly()).isTrue();
        assertThat(realm.unreadableFiles()).singleElement().satisfies(file -> {
            assertThat(file.file()).isEqualTo("00-realm.yaml");
            assertThat(file.line()).isEqualTo(2);
        });
        assertThat(realm.clients())
                .extracting(client -> client.definition().clientId().raw())
                .containsExactly("app");
    }

    @Test
    void sourcesAreTheFilesAsWritten() {
        Map<String, String> sources = this.files.sources("split");

        assertThat(sources).hasSize(4);
        assertThat(sources.get("00-realm.yaml")).startsWith("# The realm and its settings");
    }

    @Test
    void aFileThatDeclaresNoRealmIsNotLoaded(@TempDir final Path root) throws IOException {
        Path folder = Files.createDirectory(root.resolve("shop"));
        Files.writeString(folder.resolve("00-realm.yaml"), "realm: shop\n");
        Files.writeString(folder.resolve("20-clients.yaml"), "realm: shop\nclients:\n  - clientId: web\n");
        Files.writeString(folder.resolve("kcc-targets.yaml"), "targets:\n  local:\n    url: http://example.org\n");

        RealmDefinitionFiles definitions = new RealmDefinitionFiles(root);
        RealmDefinition realm = definitions.load("shop").orElseThrow();

        assertThat(realm.isReadOnly()).isFalse();
        assertThat(realm.clients()).hasSize(1);
        assertThat(definitions.sources("shop").keySet()).containsExactly("00-realm.yaml", "20-clients.yaml");
    }

    @Test
    void onlyTheFoldersThatHoldARealmFileAreRealms(@TempDir final Path root) throws IOException {
        Files.createDirectories(root.resolve("bin"));
        Files.writeString(root.resolve("bin/tool.jar"), "");
        Files.createDirectories(root.resolve("docs"));
        Files.writeString(root.resolve("docs/package.json"), "{\"name\": \"docs\"}\n");
        Files.createDirectories(root.resolve("shop"));
        Files.writeString(root.resolve("shop/00-realm.yaml"), "realm: shop\n");
        RealmDefinitionFiles definitions = new RealmDefinitionFiles(root);

        assertThat(definitions.folders()).containsExactly("shop");
        assertThat(definitions.singleRealmFolder()).isEmpty();
        assertThat(definitions.load("bin")).isEmpty();
        assertThat(definitions.load("docs")).isEmpty();
        assertThat(definitions.load("shop")).isPresent();
    }

    @Test
    void aRootThatHoldsARealmFileIsTheFolderOfASingleRealm(@TempDir final Path root) throws IOException {
        Files.writeString(root.resolve("00-realm.json"), "{\"realm\": \"solo\"}\n");
        Files.writeString(root.resolve("kcc-targets.yaml"), "targets: {}\n");
        String name = root.toAbsolutePath().normalize().getFileName().toString();
        RealmDefinitionFiles definitions = new RealmDefinitionFiles(root);

        assertThat(definitions.folders()).containsExactly(name);
        assertThat(definitions.singleRealmFolder()).contains(name);
        assertThat(definitions.load(".")).isPresent();
        assertThat(definitions.load(name).orElseThrow().realm())
                .map(TemplatedValue::raw)
                .contains("solo");
        assertThat(definitions.sources(".")).containsOnlyKeys("00-realm.json");
        assertThat(definitions.load("other")).isEmpty();
    }

    @Test
    void aRootWithRealmFilesAndRealmFoldersOfTheSameRealmIsOneRealm(@TempDir final Path root) throws IOException {
        Files.writeString(root.resolve("00-realm.yaml"), "realm: shop\n");
        Files.createDirectories(root.resolve("shop"));
        Files.writeString(root.resolve("shop/00-realm.yaml"), "realm: shop\n");
        String name = root.toAbsolutePath().normalize().getFileName().toString();
        RealmDefinitionFiles definitions = new RealmDefinitionFiles(root);

        assertThat(definitions.singleRealmFolder()).contains(name);
        assertThat(definitions.folders()).containsExactly(name);
        assertThat(definitions.load(".")).isPresent();
    }

    @Test
    void aSingleRealmRootWithRealmSubFoldersOfTheSameRealmOpens(@TempDir final Path root) throws IOException {
        Files.writeString(root.resolve("00-realm.yaml"), "realm: \"{{env}}-shop\"\n");
        Files.createDirectories(root.resolve("clients"));
        Files.writeString(root.resolve("clients/04-a.yaml"), "realm: \"{{env}}-shop\"\nclients:\n  - clientId: web\n");
        String name = root.toAbsolutePath().normalize().getFileName().toString();
        RealmDefinitionFiles definitions = new RealmDefinitionFiles(root);

        assertThat(definitions.singleRealmFolder()).contains(name);
        assertThat(definitions.folders()).containsExactly(name);
        assertThat(definitions.load(".").orElseThrow().clients())
                .extracting(client -> client.definition().clientId().raw())
                .containsExactly("web");
    }

    @Test
    void aSubFolderOfAnotherRealmIsRefusedAtLoading(@TempDir final Path root) throws IOException {
        Files.writeString(root.resolve("00-realm.yaml"), "realm: shop\n");
        Files.createDirectories(root.resolve("billing"));
        Files.writeString(root.resolve("billing/00-realm.yaml"), "realm: billing\n");
        String name = root.toAbsolutePath().normalize().getFileName().toString();
        RealmDefinitionFiles definitions = new RealmDefinitionFiles(root);
        String message = "The files of the realm folder '" + name + "' declare different realms: 'shop'"
                + " (00-realm.yaml), 'billing' (billing/00-realm.yaml): keep the files of one realm per folder";

        assertThatThrownBy(() -> definitions.load("."))
                .isInstanceOf(DifferentRealmsInFolderException.class)
                .hasMessage(message);
        assertThatThrownBy(() -> definitions.importFiles(".", Map.of()))
                .isInstanceOf(DifferentRealmsInFolderException.class)
                .hasMessage(message);
        assertThat(definitions.folders()).containsExactly(name);
        assertThat(definitions.singleRealmFolder()).contains(name);
    }

    @Test
    void aFileUnreadableBeforeRenderingIsNotCompared(@TempDir final Path root) throws IOException {
        Files.writeString(root.resolve("00-realm.yaml"), "realm: shop\n");
        Files.createDirectories(root.resolve("clients"));
        Files.writeString(
                root.resolve("clients/x.yaml"), "realm: shop\n{{#list}}\nrealm: other\n{{/list}}\nclients: []\n");

        assertThat(new RealmDefinitionFiles(root).load(".")).isPresent();
    }

    @Test
    void aFolderThatHoldsOnlyHiddenRealmFilesIsNoRealmFolder(@TempDir final Path root) throws IOException {
        Files.createDirectories(root.resolve("shop"));
        Files.writeString(root.resolve("shop/.00-realm.yaml"), "realm: shop\n");
        Files.createDirectories(root.resolve(".hidden"));
        Files.writeString(root.resolve(".hidden/00-realm.yaml"), "realm: hidden\n");
        RealmDefinitionFiles definitions = new RealmDefinitionFiles(root);

        assertThat(definitions.folders()).isEmpty();
        assertThat(definitions.load("shop")).isEmpty();
        assertThat(definitions.load(".hidden")).isEmpty();
    }

    @Test
    void theDotOpensTheRealmUnderTheNameOfTheRootFolder(@TempDir final Path root) throws IOException {
        Files.writeString(root.resolve("00-realm.yaml"), "realm: solo\nenabled:   true\n");
        Files.writeString(root.resolve("20-clients.yaml"), "realm: solo\nclients:\n  - clientId: web\n");
        String name = root.toAbsolutePath().normalize().getFileName().toString();
        RealmDefinitionFiles definitions = new RealmDefinitionFiles(root);

        assertThat(definitions.load(".").orElseThrow().folder()).isEqualTo(name);
        assertThat(definitions.load(name).orElseThrow().folder()).isEqualTo(name);
        assertThat(definitions.unformattedFiles(".")).isNotNull();
        assertThat(definitions.importFiles(".", Map.of())).hasSize(2);
        assertThat(definitions.planReorganization(".")).isNotNull();
        assertThat(definitions.format(".")).containsExactly("00-realm.yaml");
    }

    @Test
    void aRootWithRealmFilesRefusesToCreateARealm(@TempDir final Path root) throws IOException {
        Files.writeString(root.resolve("00-realm.yaml"), "realm: solo\n");
        Files.createDirectories(root.resolve("shop"));
        Files.writeString(root.resolve("shop/00-realm.yaml"), "realm: solo\n");
        RealmDefinitionFiles definitions = new RealmDefinitionFiles(root);

        assertThatThrownBy(() -> definitions.createRealm(
                        "new", TemplatedValue.of("new"), DefinitionFormat.YAML, ElementKeys.empty(), Optional.empty()))
                .isInstanceOf(SingleRealmFolderException.class);
        assertThatThrownBy(() -> definitions.createExtractedRealm("new", DefinitionFormat.YAML, "{\"realm\":\"new\"}"))
                .isInstanceOf(SingleRealmFolderException.class);
        assertThat(root.resolve("new")).doesNotExist();
    }

    @Test
    void theRootHoldsAnEntryWhateverItsCaseAndWhatItHolds(@TempDir final Path root) throws IOException {
        Files.createDirectories(root.resolve("bin"));
        Files.createDirectories(root.resolve("shop"));
        Files.writeString(root.resolve("shop/00-realm.yaml"), "realm: shop\n");
        RealmDefinitionFiles definitions = new RealmDefinitionFiles(root);

        assertThat(definitions.holdsEntry("BIN")).isTrue();
        assertThat(definitions.holdsEntry("Shop")).isTrue();
        assertThat(definitions.holdsEntry("free")).isFalse();
    }

    @Test
    void aFolderThatCannotBeListedIsNoRealmFolder(@TempDir final Path root) throws IOException {
        Files.createDirectories(root.resolve("shop"));
        Files.writeString(root.resolve("shop/00-realm.yaml"), "realm: shop\n");
        Path locked = Files.createDirectories(root.resolve("locked"));
        Assumptions.assumeTrue(
                locked.getFileSystem().supportedFileAttributeViews().contains("posix"), "POSIX permissions needed");
        Files.setPosixFilePermissions(locked, Set.of());
        try {
            Assumptions.assumeFalse(Files.isReadable(locked), "the permissions do not apply to this user");
            RealmDefinitionFiles definitions = new RealmDefinitionFiles(root);

            assertThat(definitions.folders()).containsExactly("shop");
            assertThat(definitions.load("shop")).isPresent();
            assertThat(definitions.load("locked")).isEmpty();
        } finally {
            Files.setPosixFilePermissions(locked, PosixFilePermissions.fromString("rwx------"));
        }
    }

    private static Path subFoldersRealm(final Path root) throws IOException {
        Path shop = Files.createDirectories(root.resolve("shop"));
        Files.writeString(shop.resolve("00-realm.yaml"), "realm: shop\n");
        Files.createDirectories(shop.resolve("a"));
        Files.writeString(shop.resolve("a/clients.yaml"), "realm: shop\nclients:\n  - clientId: one\n");
        Files.createDirectories(shop.resolve("b"));
        Files.writeString(shop.resolve("b/clients.yaml"), "realm: shop\nclients:\n  - clientId: two\n");
        Files.createDirectories(shop.resolve("clients"));
        Files.writeString(shop.resolve("clients/09-test.qua.yaml"), "realm: shop\nclients:\n  - clientId: qa-only\n");
        return shop;
    }

    @Test
    void loadsTheElementsOfSubFoldersWithTheirRelativePath(@TempDir final Path root) throws IOException {
        subFoldersRealm(root);

        RealmDefinition realm = new RealmDefinitionFiles(root).load("shop").orElseThrow();

        assertThat(realm.clients())
                .extracting(
                        client -> client.definition().clientId().raw(),
                        client -> client.origin().file())
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple("one", "a/clients.yaml"),
                        org.assertj.core.groups.Tuple.tuple("two", "b/clients.yaml"),
                        org.assertj.core.groups.Tuple.tuple("qa-only", "clients/09-test.qua.yaml"));
    }

    @Test
    void formatNamesTheFilesOfSubFolders(@TempDir final Path root) throws IOException {
        Path shop = subFoldersRealm(root);
        Files.writeString(shop.resolve("a/clients.yaml"), "realm: shop\nenabled:   true\n");
        Files.writeString(shop.resolve("b/clients.yaml"), "realm: shop\nenabled:   true\n");
        RealmDefinitionFiles definitions = new RealmDefinitionFiles(root);

        assertThat(definitions.unformattedFiles("shop")).containsExactly("a/clients.yaml", "b/clients.yaml");
        assertThat(definitions.format("shop")).containsExactly("a/clients.yaml", "b/clients.yaml");
        assertThat(definitions.sources("shop"))
                .containsOnlyKeys("00-realm.yaml", "a/clients.yaml", "b/clients.yaml", "clients/09-test.qua.yaml");
    }
}
