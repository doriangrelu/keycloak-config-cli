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

import io.github.doriangrelu.keycloak.config.domain.definition.KeyTarget;
import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyChange;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyValue;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ChangeKeysTest {

    private static final String REALM = "realm: demo\n";

    @TempDir
    Path root;

    private Path folder;
    private RealmDefinitionFiles files;

    @BeforeEach
    void setUp() throws IOException {
        this.folder = Files.createDirectories(this.root.resolve("demo"));
        this.files = new RealmDefinitionFiles(this.root);
    }

    private void write(final String name, final String content) throws IOException {
        Files.writeString(this.folder.resolve(name), content, StandardCharsets.UTF_8);
    }

    private String read(final String name) throws IOException {
        return Files.readString(this.folder.resolve(name), StandardCharsets.UTF_8);
    }

    private TreeObject tree(final String name) throws IOException {
        return DocumentTrees.parse(name, read(name)).root();
    }

    /** The client at an index of the list of a file, as a target. */
    private KeyTarget client(final String name, final int index) throws IOException {
        TreeObject client = tree(name).objects("clients").get(index);
        return new KeyTarget.Element(new Origin(name, client.line(), client.column()));
    }

    private static KeyValue scalar(final String text) {
        return new KeyValue.Scalar(TemplatedValue.of(text));
    }

    private static KeyValue listed(final String... values) {
        return new KeyValue.Listed(
                List.of(values).stream().map(TemplatedValue::of).toList());
    }

    private static KeyChange set(final String key, final KeyValue after) {
        return KeyChange.set(KeyPath.parse(key), Optional.empty(), after);
    }

    private static KeyChange remove(final String key) {
        return KeyChange.remove(KeyPath.parse(key), scalar("x"));
    }

    private List<String> change(final KeyTarget target, final KeyChange... changes) {
        return this.files.changeKeys("demo", Map.of(target, List.of(changes)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"yaml", "json"})
    void aScalarIsReplaced(final String extension) throws IOException {
        String name = "20-clients." + extension;
        write(
                name,
                extension.equals("yaml")
                        ? REALM + "clients:\n  - clientId: app\n    implicitFlowEnabled: true\n"
                        : "{\n  \"realm\": \"demo\",\n  \"clients\": [\n    {\n      \"clientId\": \"app\",\n"
                                + "      \"implicitFlowEnabled\": true\n    }\n  ]\n}\n");

        List<String> written = change(client(name, 0), set("implicitFlowEnabled", scalar("false")));

        assertThat(written).containsExactly(name);
        assertThat(tree(name).objects("clients").getFirst().bool("implicitFlowEnabled"))
                .hasValue(false);
        assertThat(read(name)).contains(extension.equals("yaml") ? "implicitFlowEnabled: false" : "\": false");
    }

    @ParameterizedTest
    @ValueSource(strings = {"yaml", "json"})
    void aMissingNestedKeyCreatesItsParents(final String extension) throws IOException {
        String name = "20-clients." + extension;
        write(
                name,
                extension.equals("yaml")
                        ? REALM + "clients:\n  - clientId: app\n"
                        : "{\n  \"realm\": \"demo\",\n  \"clients\": [\n    {\n      \"clientId\": \"app\"\n    }\n"
                                + "  ]\n}\n");

        change(client(name, 0), set("attributes.\"pkce.code.challenge.method\"", scalar("S256")));

        assertThat(tree(name).objects("clients").getFirst().textEntries("attributes"))
                .containsExactly(Map.entry("pkce.code.challenge.method", "S256"));
    }

    @Test
    void aListKeepsItsStyle() throws IOException {
        write(
                "20-clients.yaml",
                REALM + "clients:\n  - clientId: app\n    webOrigins: [a, b]\n    redirectUris:\n      - /one\n");

        change(
                client("20-clients.yaml", 0),
                set("webOrigins", listed("a", "c")),
                set("redirectUris", listed("/one", "/two")));

        assertThat(read("20-clients.yaml"))
                .isEqualTo(REALM
                        + "clients:\n  - clientId: app\n    webOrigins: [a, c]\n    redirectUris:\n"
                        + "      - /one\n      - /two\n");
    }

    @Test
    void aRemovedKeyLeavesItsParent() throws IOException {
        write(
                "20-clients.yaml",
                REALM + "clients:\n  - clientId: app\n    attributes:\n      pkce.code.challenge.method: plain\n");

        change(client("20-clients.yaml", 0), remove("attributes.\"pkce.code.challenge.method\""));

        TreeObject app = tree("20-clients.yaml").objects("clients").getFirst();
        assertThat(app.shape("attributes")).isEqualTo(TreeObject.Shape.OBJECT);
        assertThat(app.textEntries("attributes")).isEmpty();
    }

    @Test
    void aMissingKeyToRemoveChangesNothing() throws IOException {
        String content = REALM + "clients:\n  - clientId: app\n";
        write("20-clients.yaml", content);

        List<String> written =
                change(client("20-clients.yaml", 0), remove("attributes.\"pkce.code.challenge.method\""));

        assertThat(written).isEmpty();
        assertThat(read("20-clients.yaml")).isEqualTo(content);
    }

    @Test
    void aListEmptiedStaysEmpty() throws IOException {
        write("20-clients.yaml", REALM + "clients:\n  - clientId: app\n    redirectUris:\n      - \"*\"\n");

        change(client("20-clients.yaml", 0), set("redirectUris", listed()));

        TreeObject app = tree("20-clients.yaml").objects("clients").getFirst();
        assertThat(app.shape("redirectUris")).isEqualTo(TreeObject.Shape.SCALARS);
        assertThat(app.texts("redirectUris")).isEmpty();
        assertThat(read("20-clients.yaml")).contains("redirectUris: []");
    }

    @Test
    void aKeyUnderANonObjectIsLeftOut() throws IOException {
        String content = REALM + "clients:\n  - clientId: app\n    attributes: plain\n";
        write("20-clients.yaml", content);

        List<String> written = change(
                client("20-clients.yaml", 0),
                set("attributes.\"pkce.code.challenge.method\"", scalar("S256")),
                remove("attributes.other"));

        assertThat(written).isEmpty();
        assertThat(read("20-clients.yaml")).isEqualTo(content);
    }

    @Test
    void aRoleOfAClientAndASubGroupAreChangedAtTheirOrigin() throws IOException {
        write("30-roles.yaml", REALM + "roles:\n  client:\n    shop:\n      - name: admin\n      - name: viewer\n");
        write("40-groups.yaml", REALM + "groups:\n  - name: staff\n    subGroups:\n      - name: admins\n");
        TreeObject viewer = tree("30-roles.yaml")
                .object("roles")
                .orElseThrow()
                .object("client")
                .orElseThrow()
                .objects("shop")
                .get(1);
        TreeObject admins = tree("40-groups.yaml")
                .objects("groups")
                .getFirst()
                .objects("subGroups")
                .getFirst();
        Map<KeyTarget, List<KeyChange>> changes = new LinkedHashMap<>();
        changes.put(
                new KeyTarget.Element(new Origin("30-roles.yaml", viewer.line(), viewer.column())),
                List.of(set("description", scalar("Reads"))));
        changes.put(
                new KeyTarget.Element(new Origin("40-groups.yaml", admins.line(), admins.column())),
                List.of(set("attributes.level", listed("high"))));

        List<String> written = this.files.changeKeys("demo", changes);

        assertThat(written).containsExactly("30-roles.yaml", "40-groups.yaml");
        assertThat(read("30-roles.yaml"))
                .isEqualTo(REALM + "roles:\n  client:\n    shop:\n      - name: admin\n      - name: viewer\n"
                        + "        description: Reads\n");
        assertThat(tree("40-groups.yaml")
                        .objects("groups")
                        .getFirst()
                        .objects("subGroups")
                        .getFirst()
                        .textLists("attributes"))
                .containsExactly(Map.entry("level", List.of("high")));
    }

    @Test
    void anUnknownOriginWritesNothing() throws IOException {
        String clients = REALM + "clients:\n  - clientId: app\n    implicitFlowEnabled: true\n";
        write("20-clients.yaml", clients);
        write("00-realm.yaml", REALM + "eventsEnabled: false\n");
        Map<KeyTarget, List<KeyChange>> changes = new LinkedHashMap<>();
        changes.put(new KeyTarget.Realm("00-realm.yaml"), List.of(set("eventsEnabled", scalar("true"))));
        changes.put(
                new KeyTarget.Element(new Origin("20-clients.yaml", 42, 3)),
                List.of(set("implicitFlowEnabled", scalar("false"))));

        assertThatThrownBy(() -> this.files.changeKeys("demo", changes)).isInstanceOf(IllegalStateException.class);
        assertThat(read("00-realm.yaml")).isEqualTo(REALM + "eventsEnabled: false\n");
        assertThat(read("20-clients.yaml")).isEqualTo(clients);
    }

    @ParameterizedTest
    @ValueSource(strings = {"yaml", "json"})
    void aNumberIsWrittenAsANumberAndALeadingZeroAsText(final String extension) throws IOException {
        String name = "00-realm." + extension;
        write(name, extension.equals("yaml") ? REALM : "{\n  \"realm\": \"demo\"\n}\n");

        change(
                new KeyTarget.Realm(name),
                set("accessTokenLifespan", scalar("300")),
                set("mode", scalar("0755")),
                set("offset", scalar("-12")));

        String text = read(name);
        if (extension.equals("yaml")) {
            assertThat(text).contains("accessTokenLifespan: 300\n", "offset: -12\n");
            assertThat(text).doesNotContain("mode: 0755");
            assertThat(tree(name).text("mode")).hasValue("0755");
        } else {
            assertThat(text).contains("\"accessTokenLifespan\": 300", "\"mode\": \"0755\"", "\"offset\": -12");
        }
    }

    @Test
    void aRealmKeyIsWrittenAtTheTopLevel() throws IOException {
        write("00-realm.yaml", REALM + "eventsEnabled: false\n");

        List<String> written = change(
                new KeyTarget.Realm("00-realm.yaml"),
                set("eventsEnabled", scalar("true")),
                set("adminEventsEnabled", scalar("true")),
                set("bruteForceStrategy", scalar("MULTIPLE")));

        assertThat(written).containsExactly("00-realm.yaml");
        assertThat(read("00-realm.yaml"))
                .isEqualTo(REALM + "eventsEnabled: true\nadminEventsEnabled: true\nbruteForceStrategy: MULTIPLE\n");
    }

    @Test
    void eachFileIsWrittenOnce() throws IOException {
        write(
                "20-clients.yaml",
                REALM + "clients:\n  - clientId: web\n    implicitFlowEnabled: true\n"
                        + "  - clientId: api\n    implicitFlowEnabled: true\n");
        Map<KeyTarget, List<KeyChange>> changes = new LinkedHashMap<>();
        changes.put(client("20-clients.yaml", 0), List.of(set("implicitFlowEnabled", scalar("false"))));
        changes.put(client("20-clients.yaml", 1), List.of(set("implicitFlowEnabled", scalar("false"))));
        changes.put(new KeyTarget.Realm("20-clients.yaml"), List.of(set("enabled", scalar("true"))));

        List<String> written = this.files.changeKeys("demo", changes);

        assertThat(written).containsExactly("20-clients.yaml");
        assertThat(read("20-clients.yaml"))
                .isEqualTo(REALM
                        + "clients:\n  - clientId: web\n    implicitFlowEnabled: false\n"
                        + "  - clientId: api\n    implicitFlowEnabled: false\nenabled: true\n");
    }

    @Test
    void theFilesWrittenAreSortedByName() throws IOException {
        write("00-realm.yaml", REALM + "eventsEnabled: false\n");
        write("20-clients.yaml", REALM + "clients:\n  - clientId: app\n");
        Map<KeyTarget, List<KeyChange>> changes = new LinkedHashMap<>();
        changes.put(client("20-clients.yaml", 0), List.of(set("description", scalar("App"))));
        changes.put(new KeyTarget.Realm("00-realm.yaml"), List.of(set("eventsEnabled", scalar("true"))));

        assertThat(this.files.changeKeys("demo", changes)).containsExactly("00-realm.yaml", "20-clients.yaml");
    }

    @Test
    void commentsAndOtherKeysAreKeptInYaml() throws IOException {
        write(
                "20-clients.yaml",
                REALM + "clients:\n  - # The shop\n    clientId: app # its identifier\n"
                        + "    # Kept for an old browser\n    implicitFlowEnabled: true\n    description: Shop\n");

        change(client("20-clients.yaml", 0), set("implicitFlowEnabled", scalar("false")));

        assertThat(read("20-clients.yaml"))
                .isEqualTo(REALM
                        + "clients:\n  - # The shop\n    clientId: app # its identifier\n"
                        + "    # Kept for an old browser\n    implicitFlowEnabled: false\n    description: Shop\n");
    }

    @Test
    void otherKeysAreKeptInJson() throws IOException {
        write(
                "20-clients.json",
                "{\n  \"realm\": \"demo\",\n  \"clients\": [\n    {\n      \"clientId\": \"app\",\n"
                        + "      \"implicitFlowEnabled\": true,\n      \"description\": \"Shop\"\n    }\n  ]\n}\n");
        this.files.format("demo");
        String before = read("20-clients.json");

        change(client("20-clients.json", 0), set("implicitFlowEnabled", scalar("false")));

        assertThat(read("20-clients.json")).isEqualTo(before.replace("true", "false"));
    }

    @Test
    void realmFileSkipsEnvironmentFiles() throws IOException {
        write("00-realm.dev.yaml", REALM + "eventsEnabled: true\n");
        write("00-realm.yaml", REALM + "eventsEnabled: false\n");
        write("20-clients.yaml", REALM + "clients: []\n");

        assertThat(this.files.realmFile("demo")).hasValue("00-realm.yaml");
    }

    @Test
    void realmFileIsEmptyWithOnlyEnvironmentFiles() throws IOException {
        write("00-realm.dev.yaml", REALM + "eventsEnabled: true\n");

        assertThat(this.files.realmFile("demo")).isEmpty();
    }
}
