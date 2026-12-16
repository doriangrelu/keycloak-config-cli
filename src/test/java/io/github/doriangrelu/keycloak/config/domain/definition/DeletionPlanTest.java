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

package io.github.doriangrelu.keycloak.config.domain.definition;

import static org.assertj.core.api.Assertions.assertThat;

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

class DeletionPlanTest {

    private static final Origin ADMIN = new Origin("30-roles.yaml", 4);
    private static final Origin ALICE = new Origin("60-users.yaml", 2);
    private static final KeyPath REALM_ROLES = KeyPath.parse("realmRoles");
    private static final Removal ALICE_ADMIN =
            new Removal.Value("60-users.yaml", Optional.of(ALICE), REALM_ROLES, "admin");

    private static Citation aliceAdmin() {
        return new Citation(
                ElementRef.realmRole("admin"),
                new Citing(CitingKind.USER, "alice", ALICE),
                REALM_ROLES,
                "admin",
                Optional.of(ALICE_ADMIN));
    }

    private static DeletionPlan plan(
            final List<DeletionPlan.Deleted> deleted,
            final List<Citation> citations,
            final List<Citation> manual,
            final List<Citation> uncertain,
            final List<Mention> mentions) {
        return new DeletionPlan(
                ElementRef.realmRole("admin"), deleted, citations, manual, uncertain, mentions, Optional.empty());
    }

    @Test
    void removalsAreThoseOfTheDeletedThenOfTheCitationsEachOnce() {
        Removal role = new Removal.Entry(ADMIN);
        DeletionPlan plan = plan(
                List.of(
                        new DeletionPlan.Deleted("role admin", ADMIN, Optional.of(role)),
                        new DeletionPlan.Deleted("sub-group /a/b", ADMIN, Optional.empty())),
                // realmRoles: [admin, admin]: two citations, one removal of every occurrence
                List.of(aliceAdmin(), aliceAdmin()),
                List.of(),
                List.of(),
                List.of());

        assertThat(plan.removals()).containsExactly(role, ALICE_ADMIN);
        assertThat(plan.files()).containsExactly("30-roles.yaml", "60-users.yaml");
        assertThat(plan.refused()).isFalse();
    }

    @Test
    void theFilesAreThoseOfEveryKindOfRemovalSorted() {
        DeletionPlan plan = plan(
                List.of(new DeletionPlan.Deleted(
                        "roles of shop (1): viewer",
                        new Origin("30-roles.yaml", 9),
                        Optional.of(new Removal.Key(
                                "30-roles.yaml", Optional.empty(), KeyPath.parse("roles.client.shop"))))),
                List.of(aliceAdmin()),
                List.of(),
                List.of(),
                List.of());

        assertThat(plan.files()).containsExactly("30-roles.yaml", "60-users.yaml");
    }

    @Test
    void aCitationLeftByHandAnUncertainOneOrAMentionRefusesTheDeletion() {
        Citation mapper = new Citation(
                ElementRef.realmRole("admin"),
                new Citing(CitingKind.IDENTITY_PROVIDER_MAPPER, "admins", new Origin("00-realm.yaml", 12)),
                KeyPath.parse("config.role"),
                "admin",
                Optional.empty());
        Mention mention = new Mention(
                new Citing(CitingKind.CLIENT, "billing", new Origin("20-clients.yaml", 3)),
                KeyPath.parse("authorizationSettings.policies.config.roles"),
                "[\"admin\"]");

        assertThat(plan(List.of(), List.of(), List.of(mapper), List.of(), List.of())
                        .refused())
                .isTrue();
        assertThat(plan(List.of(), List.of(), List.of(), List.of(aliceAdmin()), List.of())
                        .refused())
                .isTrue();
        assertThat(plan(List.of(), List.of(), List.of(), List.of(), List.of(mention))
                        .refused())
                .isTrue();
    }
}
