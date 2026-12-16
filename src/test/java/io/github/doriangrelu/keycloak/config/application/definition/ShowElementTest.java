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

package io.github.doriangrelu.keycloak.config.application.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.doriangrelu.keycloak.config.domain.definition.ApplicationType;
import io.github.doriangrelu.keycloak.config.domain.definition.ClientDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.ClientUrls;
import io.github.doriangrelu.keycloak.config.domain.definition.Defined;
import io.github.doriangrelu.keycloak.config.domain.definition.ElementType;
import io.github.doriangrelu.keycloak.config.domain.definition.GroupDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.RealmDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.RoleDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import io.github.doriangrelu.keycloak.config.domain.definition.WrittenKeys;
import io.github.doriangrelu.keycloak.config.domain.definition.WrittenValue;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citation;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citations;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citing;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.CitingKind;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Mention;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ElementRef;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Check;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.DeclarativeRule;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.ElementKeys;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Finding;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Operator;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Rule;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.RuleElement;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Severity;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ShowElementTest {

    private static final Origin SHOP_QUA = new Origin("20-clients.qua.yaml", 3);
    private static final Origin SHOP = new Origin("20-clients.yaml", 5);
    private static final Origin BILLING = new Origin("20-clients.yaml", 30);
    private static final Origin READER = new Origin("30-roles.yaml", 2);
    private static final Origin ADMIN = new Origin("30-roles.yaml", 6);
    private static final Origin GROUP_A = new Origin("40-groups.yaml", 2);
    private static final Origin GROUP_AB = new Origin("40-groups.yaml", 6);
    private static final Origin GROUP_ABC = new Origin("40-groups.yaml", 9);
    private static final Origin GROUP_Z = new Origin("40-groups.yaml", 14);

    private static final Citation GROUP_GIVES_ADMIN = new Citation(
            ElementRef.clientRole("shop", "admin"),
            new Citing(CitingKind.GROUP, "/a", GROUP_A),
            KeyPath.parse("clientRoles.shop"),
            "admin",
            Optional.empty());
    private static final Citation SCOPE_OF_SHOP = new Citation(
            ElementRef.client("shop"),
            new Citing(CitingKind.CLIENT_SCOPE_MAPPING, "shop", new Origin("50-links.yaml", 4)),
            KeyPath.parse("clientScopeMappings"),
            "shop",
            Optional.empty());
    private static final Citation SCOPE_OF_ANY_APP = new Citation(
            ElementRef.client("{{app}}"),
            new Citing(CitingKind.CLIENT_SCOPE_MAPPING, "{{app}}", new Origin("50-links.yaml", 9)),
            KeyPath.parse("clientScopeMappings"),
            "{{app}}",
            Optional.empty());
    private static final Citation SCOPE_OF_BILLING = new Citation(
            ElementRef.client("billing"),
            new Citing(CitingKind.CLIENT_SCOPE_MAPPING, "billing", new Origin("50-links.yaml", 12)),
            KeyPath.parse("clientScopeMappings"),
            "billing",
            Optional.empty());
    private static final Citation DEFAULT_GROUP_A = new Citation(
            ElementRef.group("/a"),
            new Citing(CitingKind.DEFAULT_GROUPS, "demo", new Origin("00-realm.yaml", 0)),
            KeyPath.parse("defaultGroups"),
            "/a",
            Optional.empty());
    private static final Citation DEFAULT_GROUP_AB = new Citation(
            ElementRef.group("/a/b"),
            new Citing(CitingKind.DEFAULT_GROUPS, "demo", new Origin("00-realm.yaml", 0)),
            KeyPath.parse("defaultGroups"),
            "/a/b",
            Optional.empty());
    private static final Mention BILLING_MENTIONS_SHOP = new Mention(
            new Citing(CitingKind.CLIENT, "billing", BILLING),
            KeyPath.parse("authorizationSettings.policies.config.clients"),
            "[\"shop\"]");
    private static final Mention SHOP_MENTIONS_ITSELF = new Mention(
            new Citing(CitingKind.CLIENT, "shop", SHOP),
            KeyPath.parse("authorizationSettings.policies.config.clients"),
            "[\"shop\"]");

    private final FakeRealmDefinitions definitions = new FakeRealmDefinitions(realm());

    private static ClientDefinition client(
            final String clientId, final ApplicationType type, final String description, final ClientUrls urls) {
        return new ClientDefinition(
                TemplatedValue.of(clientId),
                Optional.of(TemplatedValue.of("Shop")),
                Optional.of(TemplatedValue.of(description)),
                type,
                List.of(TemplatedValue.of("https://shop.example.org/*")),
                List.of(),
                Map.of(),
                Optional.of(TemplatedValue.of("abc")),
                urls);
    }

    private static RealmDefinition realm() {
        ClientUrls shopUrls = new ClientUrls(
                Optional.of(TemplatedValue.of("https://shop.example.org")),
                Optional.empty(),
                Optional.empty(),
                List.of(TemplatedValue.of("https://shop.example.org/bye")),
                Optional.empty(),
                Optional.empty());
        return new RealmDefinition(
                "demo",
                Optional.of(TemplatedValue.of("demo")),
                List.of(
                        new Defined<>(client("shop", ApplicationType.SERVICE, "qua", ClientUrls.none()), SHOP_QUA),
                        new Defined<>(client("shop", ApplicationType.WEB_APPLICATION, "The shop", shopUrls), SHOP),
                        new Defined<>(client("billing", ApplicationType.API, "Bills", ClientUrls.none()), BILLING)),
                List.of(
                        new Defined<>(
                                new RoleDefinition(TemplatedValue.of("reader"), Optional.empty(), Optional.empty()),
                                READER),
                        new Defined<>(
                                new RoleDefinition(
                                        TemplatedValue.of("admin"),
                                        Optional.of(TemplatedValue.of("shop")),
                                        Optional.of(TemplatedValue.of("Administers the shop"))),
                                ADMIN)),
                List.of(
                        new Defined<>(
                                new GroupDefinition(
                                        "/a",
                                        TemplatedValue.of("a"),
                                        Set.of("reader"),
                                        Map.of("shop", Set.of("admin"))),
                                GROUP_A),
                        new Defined<>(group("/a/b"), GROUP_AB),
                        new Defined<>(group("/a/b/c"), GROUP_ABC),
                        new Defined<>(group("/z"), GROUP_Z)),
                Set.of(ElementType.CLIENT, ElementType.ROLE, ElementType.GROUP),
                List.of());
    }

    private static GroupDefinition group(final String path) {
        return new GroupDefinition(
                path, TemplatedValue.of(path.substring(path.lastIndexOf('/') + 1)), Set.of(), Map.of());
    }

    private static WrittenKeys written(final Object... pairs) {
        Map<KeyPath, WrittenValue> values = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            Object value = pairs[i + 1];
            values.put(
                    KeyPath.parse((String) pairs[i]),
                    value instanceof WrittenValue written ? written : new WrittenValue.Text((String) value));
        }
        return new WrittenKeys(values);
    }

    private static WrittenValue texts(final String... raws) {
        return new WrittenValue.Texts(List.of(raws));
    }

    private ShowElement showElement() {
        this.definitions.writtenKeys.put(SHOP_QUA, written("clientId", "shop", "attributes.\"qua.only\"", "yes"));
        this.definitions.writtenKeys.put(
                SHOP,
                written(
                        "clientId", "shop",
                        "name", "Shop",
                        "description", "The shop",
                        "rootUrl", "https://shop.example.org",
                        "redirectUris", texts("https://shop.example.org/*"),
                        "publicClient", "false",
                        "standardFlowEnabled", "true",
                        "secret", "abc",
                        "attributes.\"post.logout.redirect.uris\"", "https://shop.example.org/bye",
                        "attributes.\"pkce.code.challenge.method\"", "S256",
                        "attributes.\"client.secret\"", "hard",
                        "protocolMappers",
                                new WrittenValue.Items(List.of(Map.of("config", Map.of("clientSecret", "x"))))));
        this.definitions.writtenKeys.put(
                ADMIN,
                written(
                        "name", "admin",
                        "description", "Administers the shop",
                        "composite", "true",
                        "clientRole", "true",
                        "composites.realm", texts("reader"),
                        "composites.client.billing", texts("view", "pay"),
                        "attributes.team", texts("sales")));
        this.definitions.writtenKeys.put(READER, written("name", "reader"));
        this.definitions.writtenKeys.put(
                GROUP_A,
                written(
                        "name", "a",
                        "realmRoles", texts("reader"),
                        "clientRoles.shop", texts("admin"),
                        "attributes.color", texts("blue")));
        this.definitions.citations = new Citations(
                List.of(
                        SCOPE_OF_SHOP,
                        GROUP_GIVES_ADMIN,
                        SCOPE_OF_ANY_APP,
                        SCOPE_OF_BILLING,
                        DEFAULT_GROUP_A,
                        DEFAULT_GROUP_AB),
                List.of(BILLING_MENTIONS_SHOP, SHOP_MENTIONS_ITSELF));
        return new ShowElement(this.definitions, Rules.of(Rules.NO_WILDCARD, Rules.DESCRIBED));
    }

    @Test
    void aClientShowsItsPositionsAndTheFieldsOfItsFirstCopyThatIsNoEnvironmentFile() {
        ElementDetail detail = showElement().client("demo", "shop");

        assertThat(detail.element()).isEqualTo(ElementRef.client("shop"));
        assertThat(detail.origins()).containsExactly(SHOP_QUA, SHOP);
        assertThat(detail.fields())
                .containsExactly(
                        new ElementDetail.Shown("Type", new WrittenValue.Text("Web application")),
                        new ElementDetail.Shown("Name", new WrittenValue.Text("Shop")),
                        new ElementDetail.Shown("Description", new WrittenValue.Text("The shop")),
                        new ElementDetail.Shown("Root URL", new WrittenValue.Text("https://shop.example.org")),
                        new ElementDetail.Shown("Redirect URIs", texts("https://shop.example.org/*")),
                        new ElementDetail.Shown("Post logout redirect URIs", texts("https://shop.example.org/bye")),
                        new ElementDetail.Shown("Secret", new WrittenValue.Text(ShownValues.HIDDEN)));
    }

    @Test
    void theOtherKeysOfAClientAreThoseTheFieldsDoNotShowMasked() {
        ElementDetail detail = showElement().client("demo", "shop");

        assertThat(detail.otherKeys())
                .containsExactly(
                        new ElementDetail.OtherKey(
                                KeyPath.parse("attributes.\"pkce.code.challenge.method\""),
                                new WrittenValue.Text("S256")),
                        new ElementDetail.OtherKey(
                                KeyPath.parse("attributes.\"client.secret\""),
                                new WrittenValue.Text(ShownValues.HIDDEN)),
                        new ElementDetail.OtherKey(
                                KeyPath.parse("protocolMappers"),
                                new WrittenValue.Items(
                                        List.of(Map.of("config", Map.of("clientSecret", ShownValues.HIDDEN))))));
    }

    @Test
    void aClientIsUsedByTheCitationsOfItAndOfItsRoles() {
        ElementDetail detail = showElement().client("demo", "shop");

        assertThat(detail.usedBy()).containsExactly(SCOPE_OF_SHOP, GROUP_GIVES_ADMIN);
        assertThat(detail.possiblyUsedBy()).containsExactly(SCOPE_OF_ANY_APP);
        assertThat(detail.mentions()).containsExactly(BILLING_MENTIONS_SHOP);
    }

    @Test
    void theFindingsAndTheUnverifiableChecksAreThoseOfTheChosenCopy() {
        this.definitions.elementKeys.put(
                SHOP_QUA,
                Rules.withList(
                        Rules.client(ApplicationType.API, "clientId", "shop", "description", "qua"),
                        "redirectUris",
                        "*"));
        this.definitions.elementKeys.put(
                SHOP, Rules.withList(Rules.client(ApplicationType.API, "clientId", "shop"), "redirectUris", "{{uri}}"));

        ElementDetail detail = showElement().client("demo", "shop");

        assertThat(detail.findings()).extracting(Finding::ruleId).containsExactly("client.described");
        assertThat(detail.unverifiable()).extracting(Finding::ruleId).containsExactly("client.no-wildcard");
    }

    @Test
    void anElementWithoutKeysHasNoFinding() {
        ElementDetail detail = showElement().client("demo", "billing");

        assertThat(detail.findings()).isEmpty();
        assertThat(detail.unverifiable()).isEmpty();
        assertThat(detail.usedBy()).containsExactly(SCOPE_OF_BILLING);
        assertThat(detail.otherKeys()).isEmpty();
    }

    @Test
    void aClientRoleIsFoundByItsClientAndShowsItsComposites() {
        ElementDetail detail = showElement().role("demo", "admin", Optional.of("shop"));

        assertThat(detail.element()).isEqualTo(ElementRef.clientRole("shop", "admin"));
        assertThat(detail.origins()).containsExactly(ADMIN);
        assertThat(detail.fields())
                .containsExactly(
                        new ElementDetail.Shown("Owner", new WrittenValue.Text("client shop")),
                        new ElementDetail.Shown("Description", new WrittenValue.Text("Administers the shop")),
                        new ElementDetail.Shown("Composites", texts("reader", "billing/view", "billing/pay")));
        assertThat(detail.otherKeys())
                .containsExactly(new ElementDetail.OtherKey(KeyPath.parse("attributes.team"), texts("sales")));
        assertThat(detail.usedBy()).containsExactly(GROUP_GIVES_ADMIN);
    }

    @Test
    void aRealmRoleIsOwnedByTheRealm() {
        ElementDetail detail = showElement().role("demo", "reader", Optional.empty());

        assertThat(detail.element()).isEqualTo(ElementRef.realmRole("reader"));
        assertThat(detail.fields()).containsExactly(new ElementDetail.Shown("Owner", new WrittenValue.Text("realm")));
        assertThat(detail.otherKeys()).isEmpty();
    }

    @Test
    void aGroupShowsItsRolesAndItsDirectSubGroups() {
        ElementDetail detail = showElement().group("demo", "/a");

        assertThat(detail.element()).isEqualTo(ElementRef.group("/a"));
        assertThat(detail.origins()).containsExactly(GROUP_A);
        assertThat(detail.fields())
                .containsExactly(
                        new ElementDetail.Shown("Path", new WrittenValue.Text("/a")),
                        new ElementDetail.Shown("Realm roles", texts("reader")),
                        new ElementDetail.Shown("Client roles", texts("shop/admin")),
                        new ElementDetail.Shown("Sub-groups", texts("/a/b")));
        assertThat(detail.otherKeys())
                .containsExactly(new ElementDetail.OtherKey(KeyPath.parse("attributes.color"), texts("blue")));
        assertThat(detail.usedBy()).containsExactly(DEFAULT_GROUP_A);
    }

    @Test
    void anUnknownElementIsRefused() {
        ShowElement show = showElement();

        assertThatThrownBy(() -> show.client("demo", "nope")).isInstanceOf(UnknownClientException.class);
        assertThatThrownBy(() -> show.role("demo", "admin", Optional.empty())).isInstanceOf(UnknownRoleException.class);
        assertThatThrownBy(() -> show.role("demo", "reader", Optional.of("shop")))
                .isInstanceOf(UnknownRoleException.class);
        assertThatThrownBy(() -> show.group("demo", "/nope")).isInstanceOf(UnknownGroupException.class);
        assertThatThrownBy(() -> show.client("other", "shop")).isInstanceOf(UnknownRealmFolderException.class);
    }

    private static DeclarativeRule realmRule(final String id, final String key, final String expected) {
        return new DeclarativeRule(
                id,
                RuleElement.REALM,
                Optional.empty(),
                List.of(),
                ElementKeys.empty(),
                List.of(new Check(KeyPath.parse(key), Operator.EQUALS, List.of(expected))),
                Severity.REQUIRED,
                "Set " + key + ".");
    }

    private ShowElement realmShow(final Rule... rules) {
        return new ShowElement(this.definitions, Rules.of(rules));
    }

    @Test
    void aSettingWrittenTheSameInTwoFilesIsOneSettingHeldByBoth() {
        this.definitions.realmWrittenKeys.put("00-realm.yaml", written("sslRequired", "external", "realm", "demo"));
        this.definitions.realmWrittenKeys.put("00-realm.qua.yaml", written("sslRequired", "external"));

        RealmSettings settings = realmShow().realm("demo");

        assertThat(settings.settings())
                .containsExactly(
                        new RealmSettings.Setting(
                                KeyPath.parse("sslRequired"),
                                new WrittenValue.Text("external"),
                                List.of("00-realm.yaml", "00-realm.qua.yaml")),
                        new RealmSettings.Setting(
                                KeyPath.parse("realm"), new WrittenValue.Text("demo"), List.of("00-realm.yaml")));
        assertThat(settings.varies(KeyPath.parse("sslRequired"))).isFalse();
    }

    @Test
    void aSettingWrittenDifferentlyInTwoFilesIsOneSettingPerValue() {
        this.definitions.realmWrittenKeys.put("00-realm.yaml", written("sslRequired", "external"));
        this.definitions.realmWrittenKeys.put("00-realm.qua.yaml", written("sslRequired", "none"));

        RealmSettings settings = realmShow().realm("demo");

        assertThat(settings.settings())
                .containsExactly(
                        new RealmSettings.Setting(
                                KeyPath.parse("sslRequired"),
                                new WrittenValue.Text("external"),
                                List.of("00-realm.yaml")),
                        new RealmSettings.Setting(
                                KeyPath.parse("sslRequired"),
                                new WrittenValue.Text("none"),
                                List.of("00-realm.qua.yaml")));
        assertThat(settings.varies(KeyPath.parse("sslRequired"))).isTrue();
    }

    @Test
    void aSecretWrittenAsItIsIsHiddenAndAPlaceholderIsKept() {
        this.definitions.realmWrittenKeys.put(
                "00-realm.yaml",
                written(
                        "smtpServer.password",
                        "x",
                        "smtpServer.user",
                        "noreply",
                        "smtpServer.auth",
                        "{{smtpPassword}}"));
        this.definitions.realmWrittenKeys.put("00-realm.qua.yaml", written("smtpServer.password", "{{smtpPassword}}"));

        RealmSettings settings = realmShow().realm("demo");

        assertThat(settings.settings())
                .containsExactly(
                        new RealmSettings.Setting(
                                KeyPath.parse("smtpServer.password"),
                                new WrittenValue.Text(ShownValues.HIDDEN),
                                List.of("00-realm.yaml")),
                        new RealmSettings.Setting(
                                KeyPath.parse("smtpServer.password"),
                                new WrittenValue.Text("{{smtpPassword}}"),
                                List.of("00-realm.qua.yaml")),
                        new RealmSettings.Setting(
                                KeyPath.parse("smtpServer.user"),
                                new WrittenValue.Text("noreply"),
                                List.of("00-realm.yaml")),
                        new RealmSettings.Setting(
                                KeyPath.parse("smtpServer.auth"),
                                new WrittenValue.Text("{{smtpPassword}}"),
                                List.of("00-realm.yaml")));
    }

    @Test
    void theFindingsAndTheUnverifiableChecksAreThoseOfTheRulesOfTheRealm() {
        this.definitions.realmKeys = Rules.keys("realm", "demo", "sslRequired", "{{ssl}}");

        RealmSettings settings = realmShow(
                        realmRule("realm.brute-force", "bruteForceProtected", "true"),
                        realmRule("realm.ssl", "sslRequired", "external"))
                .realm("demo");

        assertThat(settings.findings()).extracting(Finding::ruleId).containsExactly("realm.brute-force");
        assertThat(settings.unverifiable()).extracting(Finding::ruleId).containsExactly("realm.ssl");
    }

    @Test
    void aRealmWithoutSettingNorFindingIsEmpty() {
        RealmSettings settings = realmShow().realm("demo");

        assertThat(settings.settings()).isEmpty();
        assertThat(settings.findings()).isEmpty();
        assertThat(settings.unverifiable()).isEmpty();
    }

    @Test
    void anUnknownFolderHasNoSettings() {
        assertThatThrownBy(() -> realmShow().realm("other")).isInstanceOf(UnknownRealmFolderException.class);
    }
}
