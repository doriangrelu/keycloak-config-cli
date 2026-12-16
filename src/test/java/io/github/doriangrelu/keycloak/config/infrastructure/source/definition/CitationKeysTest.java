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
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citation;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citations;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Mention;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Removal;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ElementRef;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CitationKeysTest {

    private static Citations read(final String root) {
        return new RealmDefinitionFiles(Path.of("src/test/resources/definition/" + root)).citations("demo");
    }

    /** A citation on one line: the object that cites, the key and the text, the element cited, the removal. */
    private static String row(final Citation citation) {
        return position(citation.citing().origin())
                + " " + citation.citing().kind().label() + " "
                + citation.citing().name()
                + " " + citation.key() + "=" + citation.written()
                + " -> " + cited(citation.cited())
                + " | " + citation.removal().map(CitationKeysTest::removal).orElse("-");
    }

    private static String position(final Origin origin) {
        return origin.line() == 0 ? origin.file() : origin.file() + ":" + origin.line();
    }

    private static String cited(final ElementRef element) {
        return element.kind() + " " + element.clientId().map(id -> id + "/").orElse("") + element.id();
    }

    private static String removal(final Removal removal) {
        return switch (removal) {
            case Removal.Entry entry -> "entry " + position(entry.object());
            case Removal.Key key -> "key " + holder(key.file(), key.holder()) + " " + key.key();
            case Removal.Value value ->
                "value " + holder(value.file(), value.holder()) + " " + value.key() + " " + value.value();
        };
    }

    private static String holder(final String file, final Optional<Origin> holder) {
        return holder.map(CitationKeysTest::position).orElse(file);
    }

    private static String mention(final Mention mention) {
        return position(mention.citing().origin())
                + " " + mention.citing().kind().label() + " " + mention.citing().name()
                + " " + mention.key() + "=" + mention.text();
    }

    @Test
    void readsEveryCitationOfTheYamlFilesInTheOrderOfTheFiles() {
        Citations citations = read("citations");

        assertThat(citations.citations())
                .extracting(CitationKeysTest::row)
                .containsExactly(
                        "00-realm.yaml default groups defaultGroups defaultGroups=/staff -> GROUP /staff"
                                + " | value 00-realm.yaml defaultGroups /staff",
                        "30-roles.yaml:4 role admin composites.realm=viewer -> REALM_ROLE viewer"
                                + " | value 30-roles.yaml:4 composites.realm viewer",
                        "30-roles.yaml:4 role admin composites.client.shop-web=manager -> CLIENT_ROLE shop-web/manager"
                                + " | value 30-roles.yaml:4 composites.client.shop-web manager",
                        "30-roles.yaml:14 role shop-web/manager composites.realm=viewer -> REALM_ROLE viewer"
                                + " | value 30-roles.yaml:14 composites.realm viewer",
                        "30-roles.yaml:14 role shop-web/manager composites.client.shop-api=reader"
                                + " -> CLIENT_ROLE shop-api/reader"
                                + " | value 30-roles.yaml:14 composites.client.shop-api reader",
                        "40-groups.yaml:3 group /staff realmRoles=viewer -> REALM_ROLE viewer"
                                + " | value 40-groups.yaml:3 realmRoles viewer",
                        "40-groups.yaml:3 group /staff clientRoles.shop-web=manager -> CLIENT_ROLE shop-web/manager"
                                + " | value 40-groups.yaml:3 clientRoles.shop-web manager",
                        "40-groups.yaml:10 group /staff/leads realmRoles=admin -> REALM_ROLE admin"
                                + " | value 40-groups.yaml:10 realmRoles admin",
                        "40-groups.yaml:10 group /staff/leads clientRoles.shop-web=manager"
                                + " -> CLIENT_ROLE shop-web/manager"
                                + " | value 40-groups.yaml:10 clientRoles.shop-web manager",
                        "50-links.qua.yaml:3 user bob groups=/staff -> GROUP /staff"
                                + " | value 50-links.qua.yaml:3 groups /staff",
                        "50-links.yaml:3 user alice realmRoles=admin -> REALM_ROLE admin"
                                + " | value 50-links.yaml:3 realmRoles admin",
                        "50-links.yaml:3 user alice clientRoles.shop-web=manager -> CLIENT_ROLE shop-web/manager"
                                + " | value 50-links.yaml:3 clientRoles.shop-web manager",
                        "50-links.yaml:3 user alice groups=/staff/leads -> GROUP /staff/leads"
                                + " | value 50-links.yaml:3 groups /staff/leads",
                        "50-links.yaml:11 user service-account-shop-api serviceAccountClientId=shop-api"
                                + " -> CLIENT shop-api | entry 50-links.yaml:11",
                        "50-links.yaml:14 scope mapping shop-web roles=viewer -> REALM_ROLE viewer"
                                + " | value 50-links.yaml:14 roles viewer",
                        "50-links.yaml:14 scope mapping shop-web client=shop-web -> CLIENT shop-web"
                                + " | entry 50-links.yaml:14",
                        "50-links.yaml:17 scope mapping profile roles=viewer -> REALM_ROLE viewer"
                                + " | value 50-links.yaml:17 roles viewer",
                        "50-links.yaml client scope mapping shop-web clientScopeMappings.shop-web=shop-web"
                                + " -> CLIENT shop-web | key 50-links.yaml clientScopeMappings.shop-web",
                        "50-links.yaml:22 client scope mapping shop-api roles=manager -> CLIENT_ROLE shop-web/manager"
                                + " | value 50-links.yaml:22 roles manager",
                        "50-links.yaml:22 client scope mapping shop-api client=shop-api -> CLIENT shop-api"
                                + " | entry 50-links.yaml:22",
                        "50-links.yaml:26 identity provider mapper to-manager config.role=shop-web.manager"
                                + " -> CLIENT_ROLE shop-web/manager | -",
                        "50-links.yaml:30 identity provider mapper to-staff config.role=viewer -> REALM_ROLE viewer | -",
                        "50-links.yaml:30 identity provider mapper to-staff config.group=/staff -> GROUP /staff | -");
        assertThat(citations.mentions())
                .extracting(CitationKeysTest::mention)
                .containsExactly(
                        "20-clients.yaml:3 client shop-web authorizationSettings.policies.name=managers",
                        "20-clients.yaml:3 client shop-web authorizationSettings.policies.type=role",
                        "20-clients.yaml:3 client shop-web authorizationSettings.policies.config.roles="
                                + "[{\"id\":\"shop-web/manager\",\"required\":true}]");
    }

    @Test
    void aGroupCitedInAFileOfAnEnvironmentIsFound() {
        Citations citations = read("citations");

        assertThat(citations.of(ElementRef.group("/staff")))
                .extracting(citation -> citation.citing().origin().file())
                .containsExactly("00-realm.yaml", "50-links.qua.yaml", "50-links.yaml");
        assertThat(citations.mentioning(ElementRef.clientRole("shop-web", "manager")))
                .hasSize(1);
    }

    @Test
    void readsTheSameCitationsFromJsonFilesAtTheirLines() {
        Citations citations = read("citations-json");

        assertThat(citations.citations())
                .extracting(CitationKeysTest::row)
                .containsExactly(
                        "00-realm.json default groups defaultGroups defaultGroups=/staff -> GROUP /staff"
                                + " | value 00-realm.json defaultGroups /staff",
                        "30-roles.json:5 role admin composites.realm=viewer -> REALM_ROLE viewer"
                                + " | value 30-roles.json:5 composites.realm viewer",
                        "30-roles.json:5 role admin composites.client.shop-web=manager -> CLIENT_ROLE shop-web/manager"
                                + " | value 30-roles.json:5 composites.client.shop-web manager",
                        "30-roles.json:24 role shop-web/manager composites.realm=viewer -> REALM_ROLE viewer"
                                + " | value 30-roles.json:24 composites.realm viewer",
                        "30-roles.json:24 role shop-web/manager composites.client.shop-api=reader"
                                + " -> CLIENT_ROLE shop-api/reader"
                                + " | value 30-roles.json:24 composites.client.shop-api reader",
                        "40-groups.json:4 group /staff realmRoles=viewer -> REALM_ROLE viewer"
                                + " | value 40-groups.json:4 realmRoles viewer",
                        "40-groups.json:4 group /staff clientRoles.shop-web=manager -> CLIENT_ROLE shop-web/manager"
                                + " | value 40-groups.json:4 clientRoles.shop-web manager",
                        "40-groups.json:15 group /staff/leads realmRoles=admin -> REALM_ROLE admin"
                                + " | value 40-groups.json:15 realmRoles admin",
                        "40-groups.json:15 group /staff/leads clientRoles.shop-web=manager"
                                + " -> CLIENT_ROLE shop-web/manager"
                                + " | value 40-groups.json:15 clientRoles.shop-web manager",
                        "50-links.json:4 user alice realmRoles=admin -> REALM_ROLE admin"
                                + " | value 50-links.json:4 realmRoles admin",
                        "50-links.json:4 user alice clientRoles.shop-web=manager -> CLIENT_ROLE shop-web/manager"
                                + " | value 50-links.json:4 clientRoles.shop-web manager",
                        "50-links.json:4 user alice groups=/staff/leads -> GROUP /staff/leads"
                                + " | value 50-links.json:4 groups /staff/leads",
                        "50-links.json:18 user service-account-shop-api serviceAccountClientId=shop-api"
                                + " -> CLIENT shop-api | entry 50-links.json:18",
                        "50-links.json:24 scope mapping shop-web roles=viewer -> REALM_ROLE viewer"
                                + " | value 50-links.json:24 roles viewer",
                        "50-links.json:24 scope mapping shop-web client=shop-web -> CLIENT shop-web"
                                + " | entry 50-links.json:24",
                        "50-links.json:30 scope mapping profile roles=viewer -> REALM_ROLE viewer"
                                + " | value 50-links.json:30 roles viewer",
                        "50-links.json client scope mapping shop-web clientScopeMappings.shop-web=shop-web"
                                + " -> CLIENT shop-web | key 50-links.json clientScopeMappings.shop-web",
                        "50-links.json:39 client scope mapping shop-api roles=manager -> CLIENT_ROLE shop-web/manager"
                                + " | value 50-links.json:39 roles manager",
                        "50-links.json:39 client scope mapping shop-api client=shop-api -> CLIENT shop-api"
                                + " | entry 50-links.json:39",
                        "50-links.json:48 identity provider mapper to-manager config.role=shop-web.manager"
                                + " -> CLIENT_ROLE shop-web/manager | -",
                        "50-links.json:55 identity provider mapper to-staff config.role=viewer -> REALM_ROLE viewer | -",
                        "50-links.json:55 identity provider mapper to-staff config.group=/staff -> GROUP /staff | -",
                        "50-links.qua.json:4 user bob groups=/staff -> GROUP /staff"
                                + " | value 50-links.qua.json:4 groups /staff");
        assertThat(citations.mentions())
                .extracting(CitationKeysTest::mention)
                .containsExactly(
                        "20-clients.json:4 client shop-web authorizationSettings.policies.name=managers",
                        "20-clients.json:4 client shop-web authorizationSettings.policies.type=role",
                        "20-clients.json:4 client shop-web authorizationSettings.policies.config.roles="
                                + "[{\"id\":\"shop-web/manager\",\"required\":true}]");
    }

    @Test
    void aFileThatCannotBeReadIsIgnored(@TempDir final Path root) throws IOException {
        Path demo = Files.createDirectories(root.resolve("demo"));
        Files.writeString(demo.resolve("00-realm.yaml"), "realm: demo\ndefaultGroups:\n  - /staff\n");
        Files.writeString(
                demo.resolve("50-links.yaml"),
                "realm: demo\nusers:\n  - username: {{user}}\n    groups:\n      - /staff\n",
                StandardCharsets.UTF_8);

        Citations citations = new RealmDefinitionFiles(root).citations("demo");

        assertThat(citations.citations())
                .extracting(citation -> citation.citing().origin().file())
                .containsExactly("00-realm.yaml");
    }

    @Test
    void aRoleOfAMapperIsARealmRoleWhenItsPrefixIsNotAClientOfTheFolder() throws IOException {
        TreeObject document = DocumentTrees.parse(
                        "50-links.yaml",
                        "realm: demo\nidentityProviderMappers:\n  - name: m\n    config:\n      role: a.b.c\n")
                .root();

        assertThat(CitationKeys.read("50-links.yaml", document, Set.of("shop-web"))
                        .citations())
                .extracting(citation -> cited(citation.cited()))
                .containsExactly("REALM_ROLE a.b.c");
        assertThat(CitationKeys.read("50-links.yaml", document, Set.of("a", "a.b"))
                        .citations())
                .extracting(citation -> cited(citation.cited()))
                .containsExactly("CLIENT_ROLE a.b/c");
    }

    @Test
    void anEmptyListUnderTheKeyOfAClientCitesTheClientAndGoesWithIt() {
        String yaml = """
                realm: demo
                roles:
                  realm:
                    - name: admin
                      composites:
                        client:
                          shop-web: []
                  client:
                    shop-web: []
                groups:
                  - name: staff
                    clientRoles:
                      shop-web: []
                users:
                  - username: alice
                    clientRoles:
                      shop-web: []
                """;
        String json = """
                {
                  "realm": "demo",
                  "roles": {
                    "realm": [
                      {
                        "name": "admin",
                        "composites": {
                          "client": {
                            "shop-web": []
                          }
                        }
                      }
                    ],
                    "client": {
                      "shop-web": []
                    }
                  },
                  "groups": [
                    {
                      "name": "staff",
                      "clientRoles": {
                        "shop-web": []
                      }
                    }
                  ],
                  "users": [
                    {
                      "username": "alice",
                      "clientRoles": {
                        "shop-web": []
                      }
                    }
                  ]
                }
                """;

        assertThat(CitationKeys.read(
                                "30-roles.yaml",
                                DocumentTrees.parse("30-roles.yaml", yaml).root(),
                                Set.of("shop-web"))
                        .citations())
                .extracting(CitationKeysTest::row)
                .containsExactly(
                        "30-roles.yaml:4 role admin composites.client.shop-web=[] -> CLIENT shop-web"
                                + " | key 30-roles.yaml:4 composites.client.shop-web",
                        "30-roles.yaml role shop-web roles.client.shop-web=[] -> CLIENT shop-web"
                                + " | key 30-roles.yaml roles.client.shop-web",
                        "30-roles.yaml:11 group /staff clientRoles.shop-web=[] -> CLIENT shop-web"
                                + " | key 30-roles.yaml:11 clientRoles.shop-web",
                        "30-roles.yaml:15 user alice clientRoles.shop-web=[] -> CLIENT shop-web"
                                + " | key 30-roles.yaml:15 clientRoles.shop-web");
        assertThat(CitationKeys.read(
                                "30-roles.json",
                                DocumentTrees.parse("30-roles.json", json).root(),
                                Set.of("shop-web"))
                        .citations())
                .extracting(CitationKeysTest::row)
                .containsExactly(
                        "30-roles.json:5 role admin composites.client.shop-web=[] -> CLIENT shop-web"
                                + " | key 30-roles.json:5 composites.client.shop-web",
                        "30-roles.json role shop-web roles.client.shop-web=[] -> CLIENT shop-web"
                                + " | key 30-roles.json roles.client.shop-web",
                        "30-roles.json:19 group /staff clientRoles.shop-web=[] -> CLIENT shop-web"
                                + " | key 30-roles.json:19 clientRoles.shop-web",
                        "30-roles.json:27 user alice clientRoles.shop-web=[] -> CLIENT shop-web"
                                + " | key 30-roles.json:27 clientRoles.shop-web");
    }
}
