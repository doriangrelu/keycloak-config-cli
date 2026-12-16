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
import io.github.doriangrelu.keycloak.config.domain.definition.Defined;
import io.github.doriangrelu.keycloak.config.domain.definition.DeletionPlan;
import io.github.doriangrelu.keycloak.config.domain.definition.ElementType;
import io.github.doriangrelu.keycloak.config.domain.definition.GroupDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.RealmDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.RoleDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import io.github.doriangrelu.keycloak.config.domain.definition.UnreadableFile;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citation;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citations;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citing;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.CitingKind;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Mention;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Removal;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ElementRef;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.BuiltIns;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DeleteElementTest {

    private static final Origin SHOP = new Origin("20-clients.yaml", 3);
    private static final Origin SHOP_QUA = new Origin("20-clients.qua.yaml", 3);
    private static final Origin BILLING = new Origin("20-clients.yaml", 20);
    private static final Origin DEFAULT_ROLE = new Origin("30-roles.yaml", 3);
    private static final Origin ADMIN = new Origin("30-roles.yaml", 8);
    private static final Origin QUA_ADMIN = new Origin("30-roles.yaml", 12);
    private static final Origin VIEWER = new Origin("30-roles.yaml", 20);
    private static final Origin EDITOR = new Origin("30-roles.yaml", 24);
    private static final Origin PAYER = new Origin("30-roles.yaml", 30);
    private static final Origin VIEWER_QUA = new Origin("30-roles.qua.yaml", 4);
    private static final Origin GROUP_A = new Origin("40-groups.yaml", 2);
    private static final Origin GROUP_AB = new Origin("40-groups.yaml", 6);
    private static final Origin GROUP_Z = new Origin("40-groups.yaml", 12);
    private static final Origin SCOPE_SHOP = new Origin("50-links.yaml", 3);
    private static final Origin SCOPE_BILLING = new Origin("50-links.yaml", 9);
    private static final Origin SERVICE_ACCOUNT = new Origin("60-users.yaml", 2);
    private static final Origin ALICE = new Origin("60-users.yaml", 8);

    private static final Citation GROUP_A_GIVES_VIEWER = value(
            ElementRef.clientRole("shop", "viewer"), CitingKind.GROUP, "/a", GROUP_A, "clientRoles.shop", "viewer");
    private static final Citation DEFAULT_ROLE_HOLDS_EDITOR = value(
            ElementRef.clientRole("shop", "editor"),
            CitingKind.ROLE,
            "default-roles-demo",
            DEFAULT_ROLE,
            "composites.client.shop",
            "editor");
    private static final Citation EDITOR_HOLDS_VIEWER = value(
            ElementRef.clientRole("shop", "viewer"),
            CitingKind.ROLE,
            "shop/editor",
            EDITOR,
            "composites.client.shop",
            "viewer");
    private static final Citation SERVICE_ACCOUNT_OF_SHOP = new Citation(
            ElementRef.client("shop"),
            new Citing(CitingKind.USER, "service-account-shop", SERVICE_ACCOUNT),
            KeyPath.parse("serviceAccountClientId"),
            "shop",
            Optional.of(new Removal.Entry(SERVICE_ACCOUNT)));
    private static final Citation SERVICE_ACCOUNT_HAS_VIEWER = value(
            ElementRef.clientRole("shop", "viewer"),
            CitingKind.USER,
            "service-account-shop",
            SERVICE_ACCOUNT,
            "clientRoles.shop",
            "viewer");
    private static final Citation SCOPE_MAPPING_OF_SHOP = new Citation(
            ElementRef.client("shop"),
            new Citing(CitingKind.SCOPE_MAPPING, "shop", SCOPE_SHOP),
            KeyPath.parse("client"),
            "shop",
            Optional.of(new Removal.Entry(SCOPE_SHOP)));
    private static final Citation CLIENT_SCOPE_MAPPINGS_OF_SHOP = new Citation(
            ElementRef.client("shop"),
            new Citing(CitingKind.CLIENT_SCOPE_MAPPING, "shop", new Origin("50-links.yaml", 0)),
            KeyPath.parse("clientScopeMappings.shop"),
            "shop",
            Optional.of(new Removal.Key("50-links.yaml", Optional.empty(), KeyPath.parse("clientScopeMappings.shop"))));
    private static final Citation BILLING_SCOPE_HAS_VIEWER = value(
            ElementRef.clientRole("shop", "viewer"),
            CitingKind.CLIENT_SCOPE_MAPPING,
            "billing",
            SCOPE_BILLING,
            "roles",
            "viewer");
    private static final Citation ALICE_IN_AB =
            value(ElementRef.group("/a/b"), CitingKind.USER, "alice", ALICE, "groups", "/a/b");
    private static final Citation DEFAULT_GROUP_A = new Citation(
            ElementRef.group("/a"),
            new Citing(CitingKind.DEFAULT_GROUPS, "defaultGroups", new Origin("00-realm.yaml", 0)),
            KeyPath.parse("defaultGroups"),
            "/a",
            Optional.of(new Removal.Value("00-realm.yaml", Optional.empty(), KeyPath.parse("defaultGroups"), "/a")));
    private static final Citation ALICE_HAS_ADMIN =
            value(ElementRef.realmRole("admin"), CitingKind.USER, "alice", ALICE, "realmRoles", "admin");
    private static final Citation GROUP_Z_HAS_ENV_ADMIN = value(
            ElementRef.realmRole("{{env}}-admin"), CitingKind.GROUP, "/z", GROUP_Z, "realmRoles", "{{env}}-admin");
    private static final Citation MAPPER_GIVES_PAYER = new Citation(
            ElementRef.clientRole("billing", "payer"),
            new Citing(CitingKind.IDENTITY_PROVIDER_MAPPER, "payers", new Origin("00-realm.yaml", 30)),
            KeyPath.parse("config.role"),
            "billing.payer",
            Optional.empty());
    private static final Mention BILLING_MENTIONS_SHOP = new Mention(
            new Citing(CitingKind.CLIENT, "billing", BILLING),
            KeyPath.parse("authorizationSettings.policies.config.clients"),
            "[\"shop\"]");
    private static final Mention SHOP_MENTIONS_ITSELF = new Mention(
            new Citing(CitingKind.CLIENT, "shop", SHOP),
            KeyPath.parse("authorizationSettings.policies.config.clients"),
            "[\"shop\"]");

    private static final List<Citation> ALL = List.of(
            DEFAULT_GROUP_A,
            DEFAULT_ROLE_HOLDS_EDITOR,
            EDITOR_HOLDS_VIEWER,
            GROUP_A_GIVES_VIEWER,
            GROUP_Z_HAS_ENV_ADMIN,
            SCOPE_MAPPING_OF_SHOP,
            CLIENT_SCOPE_MAPPINGS_OF_SHOP,
            BILLING_SCOPE_HAS_VIEWER,
            SERVICE_ACCOUNT_OF_SHOP,
            SERVICE_ACCOUNT_HAS_VIEWER,
            ALICE_HAS_ADMIN,
            ALICE_IN_AB);

    private static Citation value(
            final ElementRef cited,
            final CitingKind kind,
            final String name,
            final Origin origin,
            final String key,
            final String written) {
        KeyPath path = KeyPath.parse(key);
        return new Citation(
                cited,
                new Citing(kind, name, origin),
                path,
                written,
                Optional.of(new Removal.Value(origin.file(), Optional.of(origin), path, written)));
    }

    private static Defined<ClientDefinition> client(final String clientId, final Origin origin) {
        return new Defined<>(
                new ClientDefinition(
                        TemplatedValue.of(clientId),
                        Optional.empty(),
                        Optional.empty(),
                        ApplicationType.API,
                        List.of(),
                        List.of(),
                        Map.of(),
                        Optional.empty()),
                origin);
    }

    private static Defined<RoleDefinition> role(final String name, final Optional<String> client, final Origin origin) {
        return new Defined<>(
                new RoleDefinition(TemplatedValue.of(name), client.map(TemplatedValue::of), Optional.empty()), origin);
    }

    private static Defined<GroupDefinition> group(final String path, final Origin origin) {
        return new Defined<>(
                new GroupDefinition(
                        path, TemplatedValue.of(path.substring(path.lastIndexOf('/') + 1)), Set.of(), Map.of()),
                origin);
    }

    private static List<Defined<ClientDefinition>> clients() {
        return List.of(client("shop", SHOP_QUA), client("shop", SHOP), client("billing", BILLING));
    }

    private static List<Defined<RoleDefinition>> roles() {
        return List.of(
                role("default-roles-demo", Optional.empty(), DEFAULT_ROLE),
                role("admin", Optional.empty(), ADMIN),
                role("qua-admin", Optional.empty(), QUA_ADMIN),
                role("viewer", Optional.of("shop"), VIEWER),
                role("editor", Optional.of("shop"), EDITOR),
                role("payer", Optional.of("billing"), PAYER),
                role("viewer", Optional.of("shop"), VIEWER_QUA));
    }

    private static List<Defined<GroupDefinition>> groups() {
        return List.of(group("/a", GROUP_A), group("/a/b", GROUP_AB), group("/z", GROUP_Z));
    }

    private static RealmDefinition realm(
            final List<Defined<ClientDefinition>> clients,
            final List<Defined<RoleDefinition>> roles,
            final List<Defined<GroupDefinition>> groups,
            final List<UnreadableFile> unreadable) {
        return new RealmDefinition(
                "demo",
                Optional.of(TemplatedValue.of("demo")),
                clients,
                roles,
                groups,
                Set.of(ElementType.CLIENT, ElementType.ROLE, ElementType.GROUP),
                unreadable);
    }

    private FakeRealmDefinitions definitions = definitions(realm(clients(), roles(), groups(), List.of()));
    private final List<String> warnings = new ArrayList<>();

    private static FakeRealmDefinitions definitions(final RealmDefinition realm) {
        FakeRealmDefinitions definitions = new FakeRealmDefinitions(realm);
        definitions.citations = new Citations(ALL, List.of());
        return definitions;
    }

    private DeleteElement deleteElement() {
        return new DeleteElement(this.definitions, Rules.none());
    }

    private DeletionPlan plan(final ElementRef element) {
        return deleteElement().plan("demo", element, this.warnings::add);
    }

    @Test
    void aClientTakesItsRolesItsServiceAccountAndEveryCitationOfItOrOfItsRoles() {
        DeletionPlan plan = plan(ElementRef.client("shop"));

        assertThat(plan.element()).isEqualTo(ElementRef.client("shop"));
        assertThat(plan.deleted())
                .containsExactly(
                        new DeletionPlan.Deleted("client shop", SHOP_QUA, Optional.of(new Removal.Entry(SHOP_QUA))),
                        new DeletionPlan.Deleted("client shop", SHOP, Optional.of(new Removal.Entry(SHOP))),
                        new DeletionPlan.Deleted(
                                "roles of shop (2): viewer, editor",
                                VIEWER,
                                Optional.of(new Removal.Key(
                                        "30-roles.yaml", Optional.empty(), KeyPath.parse("roles.client.shop")))),
                        new DeletionPlan.Deleted(
                                "roles of shop (1): viewer",
                                VIEWER_QUA,
                                Optional.of(new Removal.Key(
                                        "30-roles.qua.yaml", Optional.empty(), KeyPath.parse("roles.client.shop")))),
                        new DeletionPlan.Deleted(
                                "user service-account-shop (service account of shop)",
                                SERVICE_ACCOUNT,
                                Optional.of(new Removal.Entry(SERVICE_ACCOUNT))));
        // the composite of shop/editor, the roles of the service account and the mapping under
        // clientScopeMappings.shop go with what holds them
        assertThat(plan.citations())
                .containsExactly(
                        DEFAULT_ROLE_HOLDS_EDITOR,
                        GROUP_A_GIVES_VIEWER,
                        SCOPE_MAPPING_OF_SHOP,
                        CLIENT_SCOPE_MAPPINGS_OF_SHOP);
        assertThat(plan.manual()).isEmpty();
        assertThat(plan.uncertain()).isEmpty();
        assertThat(plan.mentions()).isEmpty();
        assertThat(plan.refused()).isFalse();
        assertThat(plan.keptDeclaration()).isEmpty();
        assertThat(plan.files())
                .containsExactly(
                        "20-clients.qua.yaml",
                        "20-clients.yaml",
                        "30-roles.qua.yaml",
                        "30-roles.yaml",
                        "40-groups.yaml",
                        "50-links.yaml",
                        "60-users.yaml");
    }

    @Test
    void aClientRoleTakesItsCopiesAndItsCitations() {
        DeletionPlan plan = plan(ElementRef.clientRole("shop", "viewer"));

        assertThat(plan.deleted())
                .containsExactly(
                        new DeletionPlan.Deleted(
                                "role viewer of client shop", VIEWER, Optional.of(new Removal.Entry(VIEWER))),
                        new DeletionPlan.Deleted(
                                "role viewer of client shop", VIEWER_QUA, Optional.of(new Removal.Entry(VIEWER_QUA))));
        assertThat(plan.citations())
                .containsExactly(
                        EDITOR_HOLDS_VIEWER,
                        GROUP_A_GIVES_VIEWER,
                        BILLING_SCOPE_HAS_VIEWER,
                        SERVICE_ACCOUNT_HAS_VIEWER);
        assertThat(plan.keptDeclaration()).isEmpty();
    }

    @Test
    void aGroupTakesItsSubGroupsAndTheirCitations() {
        DeletionPlan plan = plan(ElementRef.group("/a"));

        assertThat(plan.deleted())
                .containsExactly(
                        new DeletionPlan.Deleted("group /a", GROUP_A, Optional.of(new Removal.Entry(GROUP_A))),
                        new DeletionPlan.Deleted("sub-group /a/b", GROUP_AB, Optional.empty()));
        assertThat(plan.citations()).containsExactly(DEFAULT_GROUP_A, ALICE_IN_AB);
        assertThat(plan.keptDeclaration()).isEmpty();
    }

    @Test
    void theLastGroupOfTheRealmLeavesTheTypeDeclared() {
        this.definitions = definitions(
                realm(clients(), roles(), List.of(group("/a", GROUP_A), group("/a/b", GROUP_AB)), List.of()));

        assertThat(plan(ElementRef.group("/a")).keptDeclaration())
                .contains("The groups stay declared (groups: []): at the next import, Keycloak keeps no group"
                        + " missing from the files.");
    }

    @Test
    void theLastClientOfTheRealmLeavesTheTypeDeclared() {
        this.definitions = definitions(
                realm(List.of(client("shop", SHOP), client("shop", SHOP_QUA)), roles(), groups(), List.of()));

        assertThat(plan(ElementRef.client("shop")).keptDeclaration())
                .contains("The clients stay declared (clients: []): at the next import, Keycloak keeps no client"
                        + " missing from the files.");
    }

    @Test
    void aClientIsNotTheLastWhenAnotherRemainsInAnotherFile() {
        this.definitions = definitions(realm(
                List.of(client("shop", SHOP), client("billing", new Origin("20-clients.qua.yaml", 3))),
                roles(),
                groups(),
                List.of()));

        assertThat(plan(ElementRef.client("shop")).keptDeclaration()).isEmpty();
    }

    @Test
    void theLastRoleOfAClientOrOfTheRealmLeavesItsListDeclared() {
        this.definitions = definitions(realm(
                clients(),
                List.of(role("admin", Optional.empty(), ADMIN), role("payer", Optional.of("billing"), PAYER)),
                groups(),
                List.of()));

        assertThat(plan(ElementRef.clientRole("billing", "payer")).keptDeclaration())
                .contains("The roles of client 'billing' stay declared (roles.client.\"billing\": []): at the next"
                        + " import, Keycloak keeps no role of client 'billing' missing from the files.");
        assertThat(plan(ElementRef.realmRole("admin")).keptDeclaration())
                .contains("The realm roles stay declared (roles.realm: []): at the next import, Keycloak keeps no"
                        + " realm role missing from the files.");
    }

    @Test
    void aMapperOfAnIdentityProviderRefusesTheDeletion() {
        this.definitions.citations = new Citations(List.of(MAPPER_GIVES_PAYER), List.of());

        assertThatThrownBy(() -> plan(ElementRef.clientRole("billing", "payer")))
                .isInstanceOf(DeletionRefusedException.class)
                .hasMessageStartingWith(
                        "Role 'payer' of client 'billing' cannot be deleted: handle these citations by hand first")
                .hasMessageContaining("00-realm.yaml:30")
                .hasMessageContaining("identity provider mapper payers")
                .hasMessageContaining("config.role: billing.payer");
        assertThatThrownBy(() -> plan(ElementRef.client("billing"))).isInstanceOf(DeletionRefusedException.class);
    }

    @Test
    void theRefusalHoldsTheCitationsByHand() {
        this.definitions.citations = new Citations(List.of(MAPPER_GIVES_PAYER), List.of());

        assertThatThrownBy(() -> plan(ElementRef.clientRole("billing", "payer")))
                .isInstanceOfSatisfying(
                        DeletionRefusedException.class,
                        refused -> assertThat(refused.plan().manual()).containsExactly(MAPPER_GIVES_PAYER));
    }

    @Test
    void aMentionInTheAuthorizationSettingsOfAnotherClientRefusesTheDeletion() {
        this.definitions.citations = new Citations(ALL, List.of(BILLING_MENTIONS_SHOP));

        assertThatThrownBy(() -> plan(ElementRef.client("shop")))
                .isInstanceOf(DeletionRefusedException.class)
                .hasMessageContaining("20-clients.yaml:20")
                .hasMessageContaining("authorizationSettings.policies.config.clients");
    }

    @Test
    void aMentionInTheDeletedClientItselfIsIgnored() {
        this.definitions.citations = new Citations(ALL, List.of(SHOP_MENTIONS_ITSELF));

        DeletionPlan plan = plan(ElementRef.client("shop"));

        assertThat(plan.mentions()).isEmpty();
        assertThat(plan.refused()).isFalse();
    }

    @Test
    void aPlaceholderThatMayNameTheElementRefusesTheDeletionOtherwiseNot() {
        assertThatThrownBy(() -> plan(ElementRef.realmRole("qua-admin")))
                .isInstanceOfSatisfying(
                        DeletionRefusedException.class,
                        refused -> assertThat(refused.plan().uncertain()).containsExactly(GROUP_Z_HAS_ENV_ADMIN))
                .hasMessageContaining("realmRoles: {{env}}-admin");

        DeletionPlan admin = plan(ElementRef.realmRole("admin"));

        assertThat(admin.uncertain()).isEmpty();
        assertThat(admin.citations()).containsExactly(ALICE_HAS_ADMIN);
        assertThat(admin.deleted())
                .containsExactly(new DeletionPlan.Deleted("role admin", ADMIN, Optional.of(new Removal.Entry(ADMIN))));
    }

    @Test
    void anElementCreatedByKeycloakIsNotDeleted() {
        this.definitions = definitions(realm(
                List.of(client("realm-management", SHOP), client("shop", BILLING)),
                List.of(
                        role("offline_access", Optional.empty(), ADMIN),
                        role("default-roles-demo", Optional.empty(), DEFAULT_ROLE),
                        role("admin", Optional.empty(), QUA_ADMIN)),
                groups(),
                List.of()));
        DeleteElement deleteElement = new DeleteElement(
                this.definitions,
                Rules.withBuiltIns(new BuiltIns(Set.of("realm-management"), Set.of("offline_access"), Map.of())));

        assertThatThrownBy(() -> deleteElement.plan("demo", ElementRef.client("realm-management"), this.warnings::add))
                .isInstanceOf(BuiltInElementException.class)
                .hasMessage("Client 'realm-management' is created by Keycloak: the shell does not delete it");
        assertThatThrownBy(() -> deleteElement.plan("demo", ElementRef.realmRole("offline_access"), this.warnings::add))
                .isInstanceOf(BuiltInElementException.class)
                .hasMessage("Role 'offline_access' is created by Keycloak: the shell does not delete it");
        assertThatThrownBy(() ->
                        deleteElement.plan("demo", ElementRef.realmRole("default-roles-demo"), this.warnings::add))
                .isInstanceOf(BuiltInElementException.class);
    }

    @Test
    void anUnknownElementIsReported() {
        assertThatThrownBy(() -> plan(ElementRef.client("nope"))).isInstanceOf(UnknownClientException.class);
        assertThatThrownBy(() -> plan(ElementRef.realmRole("viewer"))).isInstanceOf(UnknownRoleException.class);
        assertThatThrownBy(() -> plan(ElementRef.clientRole("billing", "viewer")))
                .isInstanceOf(UnknownRoleException.class);
        assertThatThrownBy(() -> plan(ElementRef.group("/nope"))).isInstanceOf(UnknownGroupException.class);
        assertThatThrownBy(() -> deleteElement().plan("other", ElementRef.group("/a"), this.warnings::add))
                .isInstanceOf(UnknownRealmFolderException.class);
    }

    @Test
    void aReadOnlyRealmIsNotChanged() {
        this.definitions = definitions(
                realm(clients(), roles(), groups(), List.of(new UnreadableFile("40-groups.yaml", 3, "unquoted"))));

        assertThatThrownBy(() -> plan(ElementRef.group("/z"))).isInstanceOf(ReadOnlyRealmException.class);
    }

    @Test
    void anUnformattedFileTouchedByThePlanStopsIt() {
        this.definitions.unformatted.add("60-users.yaml");

        assertThatThrownBy(() -> plan(ElementRef.group("/a")))
                .isInstanceOf(UnformattedFileException.class)
                .hasMessage("Run 'realm format' first: 60-users.yaml");
        assertThat(plan(ElementRef.group("/z")).deleted()).hasSize(1);
    }

    @Test
    void applyingThePlanRemovesItsRemovals() {
        DeletionPlan plan = plan(ElementRef.group("/a"));
        this.definitions.removedFiles = List.of("00-realm.yaml", "40-groups.yaml", "60-users.yaml");

        List<String> written = deleteElement().apply("demo", plan);

        assertThat(written).containsExactly("00-realm.yaml", "40-groups.yaml", "60-users.yaml");
        assertThat(this.definitions.removed).containsExactly(plan.removals());
        assertThat(plan.removals())
                .containsExactly(
                        new Removal.Entry(GROUP_A),
                        DEFAULT_GROUP_A.removal().orElseThrow(),
                        ALICE_IN_AB.removal().orElseThrow());
    }

    @Test
    void filesChangedSinceThePlanRefuseItsWriting() {
        DeletionPlan plan = plan(ElementRef.group("/a"));
        // edited elsewhere before the answer: alice no longer joins /a/b
        this.definitions.citations = new Citations(
                ALL.stream().filter(citation -> !citation.equals(ALICE_IN_AB)).toList(), List.of());

        assertThatThrownBy(() -> deleteElement().apply("demo", plan))
                .isInstanceOf(RealmFilesChangedException.class)
                .hasMessage("The files of realm 'demo' changed since the plan was shown: nothing written, run the"
                        + " command again.");
        assertThat(this.definitions.removed).isEmpty();
    }

    private static Citation emptyKey(
            final String clientId, final CitingKind kind, final String name, final Origin origin, final String key) {
        KeyPath path = KeyPath.parse(key);
        Optional<Origin> holder = origin.line() == 0 ? Optional.empty() : Optional.of(origin);
        return new Citation(
                ElementRef.client(clientId),
                new Citing(kind, name, origin),
                path,
                "[]",
                Optional.of(new Removal.Key(origin.file(), holder, path)));
    }

    @Test
    void theEmptyListsOfAClientGoWithIt() {
        Citation emptyRoles = emptyKey(
                "billing", CitingKind.ROLE, "billing", new Origin("30-roles.qua.yaml", 0), "roles.client.billing");
        Citation emptyGroupRoles = emptyKey("billing", CitingKind.GROUP, "/z", GROUP_Z, "clientRoles.billing");
        this.definitions.citations = new Citations(List.of(emptyRoles, emptyGroupRoles), List.of());

        DeletionPlan plan = plan(ElementRef.client("billing"));

        assertThat(plan.citations()).containsExactly(emptyRoles, emptyGroupRoles);
        assertThat(plan.removals())
                .contains(
                        emptyRoles.removal().orElseThrow(),
                        emptyGroupRoles.removal().orElseThrow());
        assertThat(plan.files()).contains("30-roles.qua.yaml", "40-groups.yaml");
    }

    @Test
    void theKeyOfTheRolesOfAClientIsListedOnce() {
        // the same key, read empty in a file where the realm still knows roles of the client
        Citation sameKey =
                emptyKey("billing", CitingKind.ROLE, "billing", new Origin("30-roles.yaml", 0), "roles.client.billing");
        this.definitions.citations = new Citations(List.of(sameKey), List.of());

        DeletionPlan plan = plan(ElementRef.client("billing"));

        assertThat(plan.citations()).isEmpty();
        assertThat(plan.deleted()).extracting(DeletionPlan.Deleted::removal).containsOnlyOnce(sameKey.removal());
    }

    @Test
    void anElementCreatedByKeycloakIsReportedBeforeItsCitationsByHand() {
        Citation mapper = new Citation(
                ElementRef.realmRole("offline_access"),
                new Citing(CitingKind.IDENTITY_PROVIDER_MAPPER, "offline", new Origin("00-realm.yaml", 30)),
                KeyPath.parse("config.role"),
                "offline_access",
                Optional.empty());
        this.definitions = definitions(
                realm(clients(), List.of(role("offline_access", Optional.empty(), ADMIN)), groups(), List.of()));
        this.definitions.citations = new Citations(List.of(mapper), List.of());
        DeleteElement deleteElement = new DeleteElement(
                this.definitions, Rules.withBuiltIns(new BuiltIns(Set.of(), Set.of("offline_access"), Map.of())));

        assertThatThrownBy(() -> deleteElement.plan("demo", ElementRef.realmRole("offline_access"), this.warnings::add))
                .isInstanceOf(BuiltInElementException.class);
    }
}
