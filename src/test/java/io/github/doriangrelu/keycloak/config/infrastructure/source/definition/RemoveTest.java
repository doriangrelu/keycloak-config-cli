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

import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Removal;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RemoveTest {

    @TempDir
    Path root;

    private String extension;

    /** A copy of the realm {@code demo} of the fixture, in YAML or JSON. */
    private RealmDefinitionFiles files(final String extension) throws IOException {
        this.extension = extension;
        String fixture = extension.equals(".yaml") ? "remove" : "remove-json";
        Path source = Path.of("src/test/resources/definition", fixture, "demo");
        Path copy = Files.createDirectories(this.root.resolve("demo"));
        try (Stream<Path> children = Files.list(source)) {
            for (Path file : children.toList()) {
                Files.copy(file, copy.resolve(file.getFileName()));
            }
        }
        return new RealmDefinitionFiles(this.root);
    }

    private String file(final String stem) {
        return stem + this.extension;
    }

    private TreeObject read(final String stem) {
        Path file = this.root.resolve("demo").resolve(file(stem));
        return DocumentTrees.parse(file(stem), RealmDefinitionFiles.readFile(file))
                .root();
    }

    private String content(final String stem) {
        return RealmDefinitionFiles.readFile(this.root.resolve("demo").resolve(file(stem)));
    }

    /** Where an object of a file is written, found in its tree. */
    private Origin origin(final String stem, final Function<TreeObject, TreeObject> find) {
        TreeObject object = find.apply(read(stem));
        return new Origin(file(stem), object.line(), object.column());
    }

    private static List<String> names(final List<TreeObject> objects, final String key) {
        return objects.stream().map(object -> object.text(key).orElseThrow()).toList();
    }

    private static KeyPath path(final String... segments) {
        return new KeyPath(List.of(segments));
    }

    private static TreeObject group(final TreeObject root, final String name) {
        return root.objects("groups").stream()
                .filter(group -> group.text("name").orElseThrow().equals(name))
                .findFirst()
                .orElseThrow();
    }

    @ParameterizedTest
    @ValueSource(strings = {".yaml", ".json"})
    void theFixtureIsFormatted(final String extension) throws IOException {
        assertThat(files(extension).unformattedFiles("demo")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {".yaml", ".json"})
    void aClientIsRemovedFromItsList(final String extension) throws IOException {
        RealmDefinitionFiles files = files(extension);
        Origin api = origin("20-clients", root -> root.objects("clients").get(1));

        List<String> written = files.remove("demo", List.of(new Removal.Entry(api)));

        assertThat(written).containsExactly(file("20-clients"));
        assertThat(names(read("20-clients").objects("clients"), "clientId")).containsExactly("shop-web");
    }

    @Test
    void theCommentsOfTheOtherClientsStay() throws IOException {
        RealmDefinitionFiles files = files(".yaml");
        Origin api = origin("20-clients", root -> root.objects("clients").get(1));

        files.remove("demo", List.of(new Removal.Entry(api)));

        assertThat(content("20-clients"))
                .isEqualTo("realm: demo\n"
                        + "clients:\n"
                        + "  - # The shop front end\n"
                        + "    clientId: shop-web\n"
                        + "    enabled: true\n");
    }

    @ParameterizedTest
    @ValueSource(strings = {".yaml", ".json"})
    void theLastClientLeavesAnEmptyList(final String extension) throws IOException {
        RealmDefinitionFiles files = files(extension);
        Origin web = origin("20-clients", root -> root.objects("clients").get(0));
        Origin api = origin("20-clients", root -> root.objects("clients").get(1));

        files.remove("demo", List.of(new Removal.Entry(web), new Removal.Entry(api)));

        assertThat(read("20-clients").has("clients")).isTrue();
        assertThat(read("20-clients").listSize("clients")).hasValue(0);
    }

    @ParameterizedTest
    @ValueSource(strings = {".yaml", ".json"})
    void aGroupIsRemovedWithItsSubGroups(final String extension) throws IOException {
        RealmDefinitionFiles files = files(extension);
        Origin staff = origin("40-groups", root -> group(root, "staff"));

        files.remove("demo", List.of(new Removal.Entry(staff)));

        assertThat(names(read("40-groups").objects("groups"), "name")).containsExactly("guests");
    }

    @ParameterizedTest
    @ValueSource(strings = {".yaml", ".json"})
    void aSubGroupIsFoundAnywhereInTheTree(final String extension) throws IOException {
        RealmDefinitionFiles files = files(extension);
        Origin leads = origin(
                "40-groups", root -> group(root, "staff").objects("subGroups").get(0));

        files.remove("demo", List.of(new Removal.Entry(leads)));

        TreeObject staff = group(read("40-groups"), "staff");
        assertThat(staff.listSize("subGroups")).hasValue(0);
        assertThat(staff.texts("realmRoles")).containsExactly("viewer", "viewer");
    }

    @ParameterizedTest
    @ValueSource(strings = {".yaml", ".json"})
    void aUserIsRemoved(final String extension) throws IOException {
        RealmDefinitionFiles files = files(extension);
        Origin serviceAccount = origin("50-links", root -> root.objects("users").get(1));

        files.remove("demo", List.of(new Removal.Entry(serviceAccount)));

        assertThat(names(read("50-links").objects("users"), "username")).containsExactly("alice");
    }

    @ParameterizedTest
    @ValueSource(strings = {".yaml", ".json"})
    void theRolesOfAClientAreRemovedWithTheirKey(final String extension) throws IOException {
        RealmDefinitionFiles files = files(extension);

        files.remove(
                "demo",
                List.of(new Removal.Key(file("30-roles"), Optional.empty(), path("roles", "client", "shop-web"))));

        TreeObject roles = read("30-roles").object("roles").orElseThrow();
        assertThat(roles.object("client").orElseThrow().keys()).containsExactly("shop-api");
        assertThat(roles.objects("realm")).hasSize(2);
    }

    @ParameterizedTest
    @ValueSource(strings = {".yaml", ".json"})
    void aRealmRoleIsRemovedFromEveryOccurrenceAndTheListStays(final String extension) throws IOException {
        RealmDefinitionFiles files = files(extension);
        Origin staff = origin("40-groups", root -> group(root, "staff"));

        files.remove(
                "demo",
                List.of(new Removal.Value(file("40-groups"), Optional.of(staff), path("realmRoles"), "viewer")));

        TreeObject written = group(read("40-groups"), "staff");
        assertThat(written.has("realmRoles")).isTrue();
        assertThat(written.listSize("realmRoles")).hasValue(0);
        // The sub-group is another holder
        assertThat(written.objects("subGroups").get(0).texts("realmRoles")).containsExactly("viewer");
    }

    @ParameterizedTest
    @ValueSource(strings = {".yaml", ".json"})
    void anEmptyListOfClientRolesIsRemovedWithItsClient(final String extension) throws IOException {
        RealmDefinitionFiles files = files(extension);
        Origin staff = origin("40-groups", root -> group(root, "staff"));

        files.remove(
                "demo",
                List.of(new Removal.Value(
                        file("40-groups"), Optional.of(staff), path("clientRoles", "shop-web"), "manager")));

        TreeObject written = group(read("40-groups"), "staff");
        assertThat(written.textLists("clientRoles")).containsOnlyKeys("shop-api");
    }

    @ParameterizedTest
    @ValueSource(strings = {".yaml", ".json"})
    void anEmptyListOfClientCompositesIsRemovedWithItsClient(final String extension) throws IOException {
        RealmDefinitionFiles files = files(extension);
        Origin admin = origin(
                "30-roles",
                root -> root.object("roles").orElseThrow().objects("realm").get(1));

        files.remove(
                "demo",
                List.of(new Removal.Value(
                        file("30-roles"), Optional.of(admin), path("composites", "client", "shop-web"), "manager")));

        TreeObject composites = read("30-roles")
                .object("roles")
                .orElseThrow()
                .objects("realm")
                .get(1)
                .object("composites")
                .orElseThrow();
        assertThat(composites.has("client")).isTrue();
        assertThat(composites.textLists("client")).isEmpty();
        assertThat(composites.texts("realm")).containsExactly("viewer");
    }

    @ParameterizedTest
    @ValueSource(strings = {".yaml", ".json"})
    void aDefaultGroupIsRemovedFromTheRoot(final String extension) throws IOException {
        RealmDefinitionFiles files = files(extension);

        files.remove(
                "demo",
                List.of(new Removal.Value(file("00-realm"), Optional.empty(), path("defaultGroups"), "/staff")));

        assertThat(read("00-realm").texts("defaultGroups")).containsExactly("/guests");
    }

    @Test
    void theCommentAboveADefaultGroupListStays() throws IOException {
        RealmDefinitionFiles files = files(".yaml");

        files.remove(
                "demo",
                List.of(new Removal.Value(file("00-realm"), Optional.empty(), path("defaultGroups"), "/staff")));

        assertThat(content("00-realm"))
                .isEqualTo("realm: demo\n"
                        + "enabled: true\n"
                        + "# Every new user joins these groups\n"
                        + "defaultGroups:\n"
                        + "  - /guests\n");
    }

    @ParameterizedTest
    @ValueSource(strings = {".yaml", ".json"})
    void eachFileIsWrittenOnceAndTheFilesAreSorted(final String extension) throws IOException {
        RealmDefinitionFiles files = files(extension);
        Origin staff = origin("40-groups", root -> group(root, "staff"));
        Origin guests = origin("40-groups", root -> group(root, "guests"));
        Origin api = origin("20-clients", root -> root.objects("clients").get(1));
        FileTime past = FileTime.fromMillis(1_000_000_000L);
        Path untouched = this.root.resolve("demo").resolve(file("30-roles"));
        Files.setLastModifiedTime(untouched, past);

        List<String> written = files.remove(
                "demo",
                List.of(
                        new Removal.Value(file("40-groups"), Optional.of(staff), path("realmRoles"), "viewer"),
                        new Removal.Entry(api),
                        new Removal.Entry(guests)));

        assertThat(written).containsExactly(file("20-clients"), file("40-groups"));
        TreeObject groups = read("40-groups");
        assertThat(names(groups.objects("groups"), "name")).containsExactly("staff");
        assertThat(group(groups, "staff").listSize("realmRoles")).hasValue(0);
        assertThat(Files.getLastModifiedTime(untouched)).isEqualTo(past);
    }

    @ParameterizedTest
    @ValueSource(strings = {".yaml", ".json"})
    void aRemovalThatFindsNothingWritesNothing(final String extension) throws IOException {
        RealmDefinitionFiles files = files(extension);
        String before = content("20-clients");

        List<String> written = files.remove(
                "demo",
                List.of(
                        new Removal.Entry(new Origin(file("20-clients"), 90, 3)),
                        new Removal.Value(
                                file("20-clients"),
                                Optional.of(new Origin(file("20-clients"), 90, 3)),
                                path("x"),
                                "y")));

        assertThat(written).isEmpty();
        assertThat(content("20-clients")).isEqualTo(before);
    }

    @ParameterizedTest
    @ValueSource(strings = {".yaml", ".json"})
    void anObjectRemovedFirstTakesTheRemovalsInsideItWithIt(final String extension) throws IOException {
        RealmDefinitionFiles files = files(extension);
        Origin staff = origin("40-groups", root -> group(root, "staff"));

        List<String> written = files.remove(
                "demo",
                List.of(
                        new Removal.Entry(staff),
                        new Removal.Value(file("40-groups"), Optional.of(staff), path("realmRoles"), "viewer")));

        assertThat(written).containsExactly(file("40-groups"));
        assertThat(names(read("40-groups").objects("groups"), "name")).containsExactly("guests");
    }
}
