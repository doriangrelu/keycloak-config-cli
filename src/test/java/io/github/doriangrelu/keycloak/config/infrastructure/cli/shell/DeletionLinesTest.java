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

package io.github.doriangrelu.keycloak.config.infrastructure.cli.shell;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.doriangrelu.keycloak.config.domain.definition.DeletionPlan;
import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citation;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citing;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.CitingKind;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Mention;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Removal;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ElementRef;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DeletionLinesTest {

    private static final Origin ADMIN = new Origin("30-roles.yaml", 12);
    private static final KeyPath COMPOSITES = new KeyPath(List.of("composites", "client", "shop-web"));

    private static Citation citation(
            final ElementRef cited, final Citing citing, final KeyPath key, final String written) {
        return new Citation(
                cited,
                citing,
                key,
                written,
                Optional.of(new Removal.Value(citing.origin().file(), Optional.of(citing.origin()), key, written)));
    }

    /** A line of the plan: its text padded to the widest one, then where it is written. */
    private static String row(final String text, final int width, final String where) {
        return "  " + text + " ".repeat(width - text.length()) + "  " + where;
    }

    private static DeletionPlan plan(final List<Citation> citations, final Optional<String> kept) {
        return refused(citations, List.of(), List.of(), List.of(), kept);
    }

    private static DeletionPlan refused(
            final List<Citation> citations,
            final List<Citation> manual,
            final List<Citation> uncertain,
            final List<Mention> mentions,
            final Optional<String> kept) {
        Origin client = new Origin("20-clients.yaml", 9);
        return new DeletionPlan(
                ElementRef.client("shop-web"),
                List.of(
                        new DeletionPlan.Deleted("client shop-web", client, Optional.of(new Removal.Entry(client))),
                        new DeletionPlan.Deleted(
                                "roles of shop-web (2): manager, viewer",
                                new Origin("30-roles.yaml", 20),
                                Optional.empty())),
                citations,
                manual,
                uncertain,
                mentions,
                kept);
    }

    @Test
    void theValuesOfAnObjectUnderAKeyAreJoinedAndThePositionsAligned() {
        Citing admin = new Citing(CitingKind.ROLE, "shop-admin", ADMIN);
        Citing team = new Citing(CitingKind.GROUP, "/team", new Origin("40-groups.yaml", 4));
        KeyPath clientRoles = new KeyPath(List.of("clientRoles", "shop-web"));
        DeletionPlan plan = plan(
                List.of(
                        citation(ElementRef.clientRole("shop-web", "manager"), admin, COMPOSITES, "manager"),
                        citation(ElementRef.clientRole("shop-web", "manager"), team, clientRoles, "manager"),
                        citation(ElementRef.clientRole("shop-web", "viewer"), admin, COMPOSITES, "viewer")),
                Optional.of("The clients stay declared (clients: []): at the next import, Keycloak keeps no client"
                        + " missing from the files."));

        assertThat(DeletionLines.of(ShellStyle.plain(), plan))
                .containsExactly(
                        "Will be deleted:",
                        row("client shop-web", 57, "20-clients.yaml:9"),
                        row("roles of shop-web (2): manager, viewer", 57, "30-roles.yaml:20"),
                        row("shop-admin  composites.client.\"shop-web\": manager, viewer", 57, "30-roles.yaml:12"),
                        row("/team  clientRoles.\"shop-web\": manager", 57, "40-groups.yaml:4"),
                        "⚠ The clients stay declared (clients: []): at the next import, Keycloak keeps no"
                                + " client missing from the files.");
    }

    @Test
    void aCitationAtTheRootOfAFileShowsTheFileAloneAndItsKeyAlone() {
        Citing mappings = new Citing(CitingKind.CLIENT_SCOPE_MAPPING, "shop-web", new Origin("50-links.yaml", 0));
        KeyPath key = new KeyPath(List.of("clientScopeMappings", "shop-web"));
        DeletionPlan plan = plan(
                List.of(new Citation(
                        ElementRef.client("shop-web"),
                        mappings,
                        key,
                        "shop-web",
                        Optional.of(new Removal.Key("50-links.yaml", Optional.empty(), key)))),
                Optional.empty());

        assertThat(DeletionLines.of(ShellStyle.plain(), plan))
                .endsWith(row("shop-web  clientScopeMappings.\"shop-web\"", 40, "50-links.yaml"));
    }

    @Test
    void aKeyRemovedWholeShowsNoValue() {
        Citing team = new Citing(CitingKind.GROUP, "/team", new Origin("40-groups.yaml", 4));
        KeyPath key = new KeyPath(List.of("clientRoles", "shop-web"));
        DeletionPlan plan = plan(
                List.of(new Citation(
                        ElementRef.client("shop-web"),
                        team,
                        key,
                        "[]",
                        Optional.of(new Removal.Key("40-groups.yaml", Optional.of(team.origin()), key)))),
                Optional.empty());

        assertThat(DeletionLines.of(ShellStyle.plain(), plan))
                .endsWith(row("/team  clientRoles.\"shop-web\"", 38, "40-groups.yaml:4"));
    }

    @Test
    void aRefusalListsTheCitationsToHandleByHandLikeThePlan() {
        Citing mapper = new Citing(CitingKind.IDENTITY_PROVIDER_MAPPER, "to-manager", new Origin("50-links.yaml", 7));
        Citing bob = new Citing(CitingKind.USER, "bob", new Origin("50-links.yaml", 3));
        Citing api = new Citing(CitingKind.CLIENT, "shop-api", new Origin("20-clients.yaml", 31));
        KeyPath role = new KeyPath(List.of("config", "role"));
        KeyPath placeholder = new KeyPath(List.of("clientRoles", "{{app}}"));
        KeyPath policies = new KeyPath(List.of("authorizationSettings", "policies"));
        DeletionPlan plan = refused(
                List.of(),
                List.of(new Citation(
                        ElementRef.clientRole("shop-web", "manager"),
                        mapper,
                        role,
                        "shop-web.manager",
                        Optional.empty())),
                List.of(new Citation(
                        ElementRef.clientRole("shop-web", "manager"),
                        bob,
                        placeholder,
                        "manager",
                        Optional.of(new Removal.Value(
                                "50-links.yaml", Optional.of(bob.origin()), placeholder, "manager")))),
                List.of(new Mention(api, policies, "shop-web/manager")),
                Optional.empty());

        assertThat(DeletionLines.refused(ShellStyle.plain(), plan))
                .containsExactly(
                        "Client 'shop-web' cannot be deleted: handle these citations by hand first",
                        row("to-manager  config.role: shop-web.manager", 53, "50-links.yaml:7"),
                        row("bob  clientRoles.\"{{app}}\": manager", 53, "50-links.yaml:3")
                                + " (placeholder: may cite it)",
                        row("shop-api  authorizationSettings.policies  mentions it", 53, "20-clients.yaml:31"));
    }
}
