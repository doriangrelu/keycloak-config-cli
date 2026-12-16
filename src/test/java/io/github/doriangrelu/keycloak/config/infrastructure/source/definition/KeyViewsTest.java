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
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import io.github.doriangrelu.keycloak.config.domain.definition.WrittenKeys;
import io.github.doriangrelu.keycloak.config.domain.definition.WrittenValue;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.ElementKeys;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyValue;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class KeyViewsTest {

    private static final String REALM = "realm: \"{{env}}-mon-realm\"\n";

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

    private static KeyValue scalar(final String text) {
        return new KeyValue.Scalar(TemplatedValue.of(text));
    }

    private static KeyPath key(final String path) {
        return KeyPath.parse(path);
    }

    private ElementKeys onlyElement() {
        return this.files.elementKeys("demo").values().iterator().next();
    }

    private ElementKeys elementWith(final String key, final String text) {
        return this.files.elementKeys("demo").values().stream()
                .filter(keys -> keys.get(key(key)).equals(Optional.of(scalar(text))))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void aKeyHoldingAnObjectIsPresentAndItsLeavesStayReadable() throws IOException {
        write("20-clients.yaml", REALM + "clients:\n  - clientId: app\n    attributes:\n      owner: team\n");

        ElementKeys client = onlyElement();
        assertThat(client.get(key("attributes"))).contains(new KeyValue.Shapeless());
        assertThat(client.get(key("attributes.owner"))).contains(scalar("team"));
    }

    @Test
    void anAttributeWithDotsIsOneSegment() throws IOException {
        write(
                "20-clients.yaml",
                REALM + "clients:\n  - clientId: app\n    attributes:\n      pkce.code.challenge.method: S256\n");

        assertThat(onlyElement().get(key("attributes.\"pkce.code.challenge.method\"")))
                .contains(scalar("S256"));
    }

    @Test
    void aClientWithoutFlowsShowsTheDefaultsOfKeycloak() throws IOException {
        write("20-clients.yaml", REALM + "clients:\n  - clientId: app\n");

        ElementKeys keys = onlyElement();

        assertThat(keys.get(key("publicClient"))).contains(scalar("false"));
        assertThat(keys.get(key("standardFlowEnabled"))).contains(scalar("true"));
        assertThat(keys.get(key("implicitFlowEnabled"))).contains(scalar("false"));
        assertThat(keys.get(key("directAccessGrantsEnabled"))).contains(scalar("false"));
        assertThat(keys.get(key("serviceAccountsEnabled"))).contains(scalar("false"));
    }

    @Test
    void aWrittenFlowKeepsItsValue() throws IOException {
        write("20-clients.yaml", REALM + "clients:\n  - clientId: app\n    publicClient: true\n");

        assertThat(onlyElement().get(key("publicClient"))).contains(scalar("true"));
    }

    @Test
    void listsOfValuesAreListedAndListsOfObjectsHaveNoShape() throws IOException {
        write(
                "20-clients.yaml",
                REALM + "clients:\n  - clientId: app\n    redirectUris:\n      - \"{{appUrl}}/*\"\n"
                        + "    protocolMappers:\n      - name: audience\n");

        ElementKeys keys = onlyElement();

        assertThat(keys.get(key("redirectUris")))
                .contains(new KeyValue.Listed(List.of(TemplatedValue.of("{{appUrl}}/*"))));
        assertThat(keys.get(key("protocolMappers"))).contains(new KeyValue.Shapeless());
    }

    @Test
    void aNullKeyIsAbsent() throws IOException {
        write("20-clients.yaml", REALM + "clients:\n  - clientId: app\n    description:\n");

        assertThat(onlyElement().get(key("description"))).isEmpty();
    }

    @Test
    void aClientRoleKnowsItsClientAndARealmRoleDoesNot() throws IOException {
        write(
                "30-roles.yaml",
                REALM + "roles:\n  realm:\n    - name: reader\n  client:\n    frontend:\n      - name: viewer\n");

        assertThat(this.files.elementKeys("demo")).hasSize(2);
        assertThat(elementWith("name", "reader").get(key("client"))).isEmpty();
        assertThat(elementWith("name", "viewer").get(key("client"))).contains(scalar("frontend"));
    }

    @Test
    void aNestedGroupHasItsPathAndItsClientRoles() throws IOException {
        write(
                "40-groups.yaml",
                REALM + "groups:\n  - name: team\n    subGroups:\n      - name: devs\n"
                        + "        clientRoles:\n          frontend:\n            - viewer\n");

        assertThat(this.files.elementKeys("demo")).hasSize(2);
        ElementKeys devs = elementWith("path", "/team/devs");
        assertThat(devs.get(key("name"))).contains(scalar("devs"));
        assertThat(devs.get(key("clientRoles.frontend")))
                .contains(new KeyValue.Listed(List.of(TemplatedValue.of("viewer"))));
        assertThat(elementWith("path", "/team").get(key("subGroups"))).isEmpty();
    }

    @Test
    void theElementsAreKeyedByTheOriginOfLoad() throws IOException {
        write("20-clients.yaml", REALM + "clients:\n  - clientId: app\n");
        Origin loaded =
                this.files.load("demo").orElseThrow().clients().getFirst().origin();

        assertThat(this.files.elementKeys("demo")).containsOnlyKeys(loaded);
    }

    @Test
    void anUnreadableFileHasNoElement() throws IOException {
        write("20-clients.yaml", REALM + "clients:\n  - clientId: app\n");
        write("30-roles.yaml", REALM + "roles: [unclosed\n");

        Map<Origin, ElementKeys> views = this.files.elementKeys("demo");

        assertThat(views).hasSize(1);
    }

    @Test
    void theRealmKeysLeaveTheElementsOut() {
        RealmDefinitionFiles split = new RealmDefinitionFiles(Path.of("src/test/resources/definition/realms"));

        ElementKeys keys = split.realmKeys("split");

        assertThat(keys.get(key("realm"))).isPresent();
        assertThat(keys.get(key("enabled"))).contains(scalar("true"));
        assertThat(keys.values().keySet().stream().map(KeyPath::toString))
                .noneMatch(path -> path.startsWith("clients") || path.startsWith("roles") || path.startsWith("groups"));
    }

    @Test
    void theRolesAndGroupsOfASplitRealmAreKeyedByTheOriginsOfLoad() {
        RealmDefinitionFiles split = new RealmDefinitionFiles(Path.of("src/test/resources/definition/realms"));
        var realm = split.load("split").orElseThrow();
        var views = split.elementKeys("split");

        assertThat(realm.roles()).isNotEmpty();
        assertThat(realm.groups()).isNotEmpty();
        assertThat(realm.roles()).allSatisfy(defined -> assertThat(views).containsKey(defined.origin()));
        assertThat(realm.groups()).allSatisfy(defined -> assertThat(views).containsKey(defined.origin()));
    }

    private WrittenKeys onlyWritten() {
        return this.files.writtenKeys("demo").values().iterator().next();
    }

    @Test
    void theWrittenKeysOfAClientAreItsLeavesAsWritten() throws IOException {
        write("20-clients.yaml", REALM + """
                        clients:
                          - clientId: "{{env}}-web"
                            redirectUris: ["https://a.example.org/*", "{{base}}/*"]
                            attributes:
                              pkce.code.challenge.method: S256
                            protocolMappers:
                              - name: first
                                config:
                                  claim: one
                              - name: second
                            description: null
                        """);

        WrittenKeys written = onlyWritten();

        assertThat(written.values().get(key("clientId"))).isEqualTo(new WrittenValue.Text("{{env}}-web"));
        assertThat(written.values().get(key("redirectUris")))
                .isEqualTo(new WrittenValue.Texts(List.of("https://a.example.org/*", "{{base}}/*")));
        assertThat(written.values().get(new KeyPath(List.of("attributes", "pkce.code.challenge.method"))))
                .isEqualTo(new WrittenValue.Text("S256"));
        assertThat(written.values().get(key("protocolMappers")))
                .isEqualTo(new WrittenValue.Items(
                        List.of(Map.of("name", "first", "config", Map.of("claim", "one")), Map.of("name", "second"))));
        assertThat(written.values()).doesNotContainKeys(key("attributes"), key("publicClient"), key("description"));
    }

    @Test
    void theWrittenKeysOfAGroupLeaveTheSubGroupsOut() throws IOException {
        write("40-groups.yaml", REALM + """
                        groups:
                          - name: a
                            attributes:
                              team: [x]
                            subGroups:
                              - name: b
                        """);

        Map<Origin, WrittenKeys> written = this.files.writtenKeys("demo");

        assertThat(written).hasSize(2);
        WrittenKeys parent = written.values().iterator().next();
        assertThat(parent.values().keySet().stream().map(KeyPath::toString)).containsExactly("name", "attributes.team");
    }

    @Test
    void theWrittenKeysAreAtTheOriginsOfTheElementKeysAndOfTheRolesToo() throws IOException {
        write("30-roles.yaml", REALM + """
                        roles:
                          realm:
                            - name: admin
                          client:
                            web:
                              - name: reader
                        """);

        assertThat(this.files.writtenKeys("demo").keySet())
                .isEqualTo(this.files.elementKeys("demo").keySet())
                .hasSize(2);
    }

    @Test
    void aNullInAListDoesNotBreakTheWrittenKeys() throws IOException {
        write("20-clients.yaml", REALM + """
                        clients:
                          - clientId: app
                            redirectUris: [a, null]
                            protocolMappers:
                              - name: m
                                config:
                                  claim: null
                              - null
                        """);

        WrittenKeys written = onlyWritten();

        assertThat(written.values().get(key("redirectUris"))).isEqualTo(new WrittenValue.Texts(List.of("a")));
        WrittenValue.Items items = (WrittenValue.Items) written.values().get(key("protocolMappers"));
        assertThat(items.items()).hasSize(1);
    }

    @Test
    void theWrittenKeysOfAJsonFileUseTheSameOrigins() throws IOException {
        write("20-clients.json", "{\"realm\": \"r\",\n \"clients\": [\n  {\"clientId\": \"app\"}\n ]}");

        assertThat(this.files.writtenKeys("demo").keySet())
                .isEqualTo(this.files.elementKeys("demo").keySet())
                .hasSize(1);
    }

    @Test
    void theWrittenSettingsOfARealmAreItsTopLevelKeysAsWritten() throws IOException {
        write("00-realm.yaml", REALM + """
                        displayName: Demo
                        smtpServer:
                          password: secret
                          user: noreply
                        clientScopes:
                          - name: profile
                          - name: email
                        defaultDefaultClientScopes: [profile, email]
                        clients:
                          - clientId: app
                        roles:
                          realm:
                            - name: admin
                        groups:
                          - name: g
                        """);

        Map<String, WrittenKeys> written = this.files.realmWrittenKeys("demo");

        assertThat(written).containsOnlyKeys("00-realm.yaml");
        Map<KeyPath, WrittenValue> values = written.get("00-realm.yaml").values();
        assertThat(values.get(key("displayName"))).isEqualTo(new WrittenValue.Text("Demo"));
        assertThat(values.get(key("realm"))).isEqualTo(new WrittenValue.Text("{{env}}-mon-realm"));
        assertThat(values.get(key("smtpServer.password"))).isEqualTo(new WrittenValue.Text("secret"));
        assertThat(values.get(key("smtpServer.user"))).isEqualTo(new WrittenValue.Text("noreply"));
        assertThat(values.get(key("clientScopes")))
                .isEqualTo(new WrittenValue.Items(List.of(Map.of("name", "profile"), Map.of("name", "email"))));
        assertThat(values.get(key("defaultDefaultClientScopes")))
                .isEqualTo(new WrittenValue.Texts(List.of("profile", "email")));
        assertThat(values.keySet().stream().map(KeyPath::toString))
                .noneMatch(path -> path.startsWith("clients") || path.startsWith("roles") || path.startsWith("groups"));
    }

    @Test
    void theWrittenSettingsAreByFileInTheOrderOfReading() throws IOException {
        write("00-realm.yaml", REALM + "sslRequired: external\n");
        write("00-realm.qua.yaml", REALM + "sslRequired: none\n");
        write("20-clients.yaml", "clients:\n  - clientId: app\n");

        Map<String, WrittenKeys> written = this.files.realmWrittenKeys("demo");

        assertThat(written.keySet())
                .containsExactlyElementsOf(RealmFiles.realmFiles(this.folder).stream()
                        .map(f -> f.getFileName().toString())
                        .filter(name -> name.startsWith("00-"))
                        .toList());
        assertThat(written.get("00-realm.yaml").values().get(key("sslRequired")))
                .isEqualTo(new WrittenValue.Text("external"));
        assertThat(written.get("00-realm.qua.yaml").values().get(key("sslRequired")))
                .isEqualTo(new WrittenValue.Text("none"));
    }

    @Test
    void anUnreadableFileHasNoWrittenSettings() throws IOException {
        write("00-realm.yaml", REALM + "displayName: Demo\n");
        write("30-roles.yaml", REALM + "roles: [unclosed\n");

        assertThat(this.files.realmWrittenKeys("demo")).containsOnlyKeys("00-realm.yaml");
    }

    @Test
    void aRoleOfAClientAndASubGroupAreFoundByTheirOrigin() {
        TreeObject document = DocumentTrees.parse(
                        "30-roles.yaml",
                        REALM + "clients:\n  - clientId: shop\n"
                                + "roles:\n  realm:\n    - name: user\n  client:\n    shop:\n"
                                + "      - name: admin\n      - name: viewer\n"
                                + "groups:\n  - name: staff\n    subGroups:\n      - name: admins\n")
                .root();
        TreeObject viewer = document.object("roles")
                .orElseThrow()
                .object("client")
                .orElseThrow()
                .objects("shop")
                .get(1);
        TreeObject admins =
                document.objects("groups").getFirst().objects("subGroups").getFirst();
        TreeObject user =
                document.object("roles").orElseThrow().objects("realm").getFirst();
        TreeObject shop = document.objects("clients").getFirst();

        assertThat(KeyViews.objectAt(document, origin(viewer)).flatMap(found -> found.text("name")))
                .hasValue("viewer");
        assertThat(KeyViews.objectAt(document, origin(admins)).flatMap(found -> found.text("name")))
                .hasValue("admins");
        assertThat(KeyViews.objectAt(document, origin(user)).flatMap(found -> found.text("name")))
                .hasValue("user");
        assertThat(KeyViews.objectAt(document, origin(shop)).flatMap(found -> found.text("clientId")))
                .hasValue("shop");
        assertThat(KeyViews.objectAt(document, new Origin("30-roles.yaml", 99, 1)))
                .isEmpty();
    }

    private static Origin origin(final TreeObject object) {
        return new Origin("30-roles.yaml", object.line(), object.column());
    }

    @Test
    void realmKeysByFileGivesTheKeysOfEachFile() throws IOException {
        write("00-realm.yaml", REALM + "eventsEnabled: false\nsmtpServer:\n  host: mail\n");
        write("20-clients.yaml", REALM + "clients:\n  - clientId: app\n");
        write("30-roles.yaml", REALM + "roles: [unclosed\n");

        Map<String, ElementKeys> keys = this.files.realmKeysByFile("demo");

        assertThat(keys).containsOnlyKeys("00-realm.yaml", "20-clients.yaml");
        assertThat(keys.get("00-realm.yaml").values())
                .containsOnlyKeys(key("realm"), key("eventsEnabled"), key("smtpServer"), key("smtpServer.host"))
                .containsEntry(key("eventsEnabled"), scalar("false"));
        assertThat(keys.get("20-clients.yaml").values()).containsOnlyKeys(key("realm"));
    }
}
