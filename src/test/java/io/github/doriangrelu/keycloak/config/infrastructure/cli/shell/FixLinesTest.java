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

import io.github.doriangrelu.keycloak.config.application.definition.ByHand;
import io.github.doriangrelu.keycloak.config.application.definition.FixResult;
import io.github.doriangrelu.keycloak.config.application.definition.PlannedFix;
import io.github.doriangrelu.keycloak.config.application.definition.TypeChange;
import io.github.doriangrelu.keycloak.config.domain.definition.ApplicationType;
import io.github.doriangrelu.keycloak.config.domain.definition.KeyTarget;
import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Finding;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyChange;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyValue;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Outcome;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Severity;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class FixLinesTest {

    private static final ShellStyle PLAIN = ShellStyle.plain();

    private static Optional<KeyValue> scalar(final String value) {
        return Optional.of(new KeyValue.Scalar(TemplatedValue.of(value)));
    }

    private static Optional<KeyValue> listed(final String... values) {
        return Optional.of(new KeyValue.Listed(
                List.of(values).stream().map(TemplatedValue::of).toList()));
    }

    private static KeyChange change(final String key, final Optional<KeyValue> before, final Optional<KeyValue> after) {
        return new KeyChange(KeyPath.parse(key), before, after);
    }

    private static PlannedFix fix(
            final String identifier,
            final String ruleId,
            final List<KeyChange> changes,
            final Optional<TypeChange> typeChange,
            final String... files) {
        Map<KeyTarget, List<KeyChange>> writes = new java.util.LinkedHashMap<>();
        for (String file : files) {
            writes.put(
                    identifier.equals("realm") ? new KeyTarget.Realm(file) : new KeyTarget.Element(new Origin(file, 3)),
                    changes);
        }
        return new PlannedFix(identifier, ruleId, Severity.REQUIRED, changes, writes, typeChange);
    }

    @Test
    void aLineSaysTheElementTheKeysTheirValuesAndTheRule() {
        PlannedFix fix = fix(
                "shop-web",
                "client.no-implicit",
                List.of(change("implicitFlowEnabled", scalar("true"), scalar("false"))),
                Optional.empty(),
                "20-clients.yaml");

        assertThat(FixLines.labels(List.of(fix)))
                .containsExactly("shop-web  implicitFlowEnabled: true -> false  (client.no-implicit)");
    }

    @Test
    void anAbsentValueARemovedKeyAndAListAreWrittenSo() {
        PlannedFix fix = fix(
                "realm",
                "realm.scopes",
                List.of(
                        change("bruteForceProtected", Optional.empty(), scalar("true")),
                        change("defaultDefaultClientScopes", listed("profile", "offline_access"), listed("profile")),
                        change("attributes.legacy", scalar("x"), Optional.empty())),
                Optional.empty(),
                "00-realm.yaml");

        assertThat(FixLines.labels(List.of(fix)))
                .containsExactly("realm  bruteForceProtected: (absent) -> true,"
                        + " defaultDefaultClientScopes: [profile, offline_access] -> [profile],"
                        + " attributes.legacy: x -> (removed)  (realm.scopes)");
    }

    @Test
    void aSecretValueIsHiddenButAPlaceholderOrABooleanIsShown() {
        PlannedFix secret = fix(
                "shop-api",
                "client.secret.rotated",
                List.of(
                        change("secret", scalar("s3cr3t-value"), scalar("{{shopSecret}}")),
                        change("attributes.\"client.secret\"", Optional.empty(), scalar("an0ther")),
                        change("credentials.value", listed("pw1", "pw2"), Optional.empty())),
                Optional.empty(),
                "20-clients.yaml");
        PlannedFix token = fix(
                "realm",
                "realm.refresh-token-rotation",
                List.of(change("revokeRefreshToken", Optional.empty(), scalar("true"))),
                Optional.empty(),
                "00-realm.yaml");

        List<String> labels = FixLines.labels(List.of(secret, token));

        assertThat(labels.get(0))
                .isEqualTo("shop-api  secret: (hidden) -> {{shopSecret}},"
                        + " attributes.\"client.secret\": (absent) -> (hidden),"
                        + " credentials.value: [(hidden), (hidden)] -> (removed)  (client.secret.rotated)")
                .doesNotContain("s3cr3t-value")
                .doesNotContain("an0ther")
                .doesNotContain("pw1");
        assertThat(labels.get(1))
                .isEqualTo("realm     revokeRefreshToken: (absent) -> true  (realm.refresh-token-rotation)");
    }

    @Test
    void twoLinesOfOneIdentifierInDifferentFilesEachSayTheirFile() {
        PlannedFix common = fix(
                "app",
                "client.no-implicit",
                List.of(change("implicitFlowEnabled", scalar("true"), scalar("false"))),
                Optional.empty(),
                "20-clients.yaml");
        PlannedFix qua = fix(
                "app",
                "client.no-implicit",
                List.of(change("implicitFlowEnabled", scalar("yes"), scalar("false"))),
                Optional.empty(),
                "20-clients.qua.yaml");
        PlannedFix web = fix(
                "web",
                "client.no-implicit",
                List.of(change("implicitFlowEnabled", scalar("true"), scalar("false"))),
                Optional.empty(),
                "20-clients.yaml");
        PlannedFix sameFile = fix(
                "web",
                "client.no-direct-grant",
                List.of(change("directAccessGrantsEnabled", scalar("true"), scalar("false"))),
                Optional.empty(),
                "20-clients.yaml");

        assertThat(FixLines.labels(List.of(common, qua, web, sameFile)))
                .containsExactly(
                        "app  implicitFlowEnabled: true -> false  (client.no-implicit)  in 20-clients.yaml",
                        "app  implicitFlowEnabled: yes -> false  (client.no-implicit)  in 20-clients.qua.yaml",
                        "web  implicitFlowEnabled: true -> false  (client.no-implicit)",
                        "web  directAccessGrantsEnabled: true -> false  (client.no-direct-grant)");
    }

    @Test
    void theIdentifiersAreAligned() {
        PlannedFix realm = fix(
                "realm",
                "realm.ssl",
                List.of(change("sslRequired", scalar("none"), scalar("external"))),
                Optional.empty(),
                "00-realm.yaml");
        PlannedFix client = fix(
                "shop-web",
                "client.no-implicit",
                List.of(change("implicitFlowEnabled", scalar("true"), scalar("false"))),
                Optional.empty(),
                "20-clients.yaml");

        assertThat(FixLines.labels(List.of(realm, client)))
                .containsExactly(
                        "realm     sslRequired: none -> external  (realm.ssl)",
                        "shop-web  implicitFlowEnabled: true -> false  (client.no-implicit)");
    }

    @Test
    void aTypeChangeAndSeveralFilesAreAnnounced() {
        PlannedFix fix = fix(
                "shop-web",
                "client.no-implicit",
                List.of(change("implicitFlowEnabled", scalar("true"), scalar("false"))),
                Optional.of(new TypeChange(ApplicationType.CUSTOM, ApplicationType.SPA)),
                "20-clients.yaml",
                "20-clients.qua.yaml");

        assertThat(FixLines.labels(List.of(fix)))
                .containsExactly("shop-web  implicitFlowEnabled: true -> false  (client.no-implicit)"
                        + "  type: custom -> spa  in 20-clients.qua.yaml, 20-clients.yaml");
    }

    @Test
    void thePlanIsATitleAndAnIndentedLinePerFix() {
        PlannedFix fix = fix(
                "realm",
                "realm.ssl",
                List.of(change("sslRequired", scalar("none"), scalar("external"))),
                Optional.empty(),
                "00-realm.yaml");

        assertThat(FixLines.plan(PLAIN, List.of(fix)))
                .containsExactly("Fixes:", "  realm  sslRequired: none -> external  (realm.ssl)");
    }

    @Test
    void theFindingsByHandHaveTheirSeverityRuleAndMessage() {
        List<ByHand> byHand = List.of(
                new ByHand(
                        "shop-web",
                        new Finding(
                                "client.redirect-uris.no-wildcard", Severity.REQUIRED, "No wildcard.", Outcome.FAILED)),
                new ByHand("realm", new Finding("realm.password-policy", Severity.ADVICE, "Longer.", Outcome.FAILED)));

        assertThat(FixLines.byHand(PLAIN, byHand))
                .containsExactly(
                        "To fix by hand:",
                        "  shop-web  [required] client.redirect-uris.no-wildcard: No wildcard.",
                        "  realm     [advice] realm.password-policy: Longer.");
        assertThat(FixLines.byHand(PLAIN, List.of())).isEmpty();
    }

    @Test
    void theResultSaysWhatWasWrittenAndWhatRemains() {
        assertThat(FixLines.result(PLAIN, new FixResult(List.of("00-realm.yaml", "20-clients.yaml"), 3, 2)))
                .containsExactly(
                        "\u2714 3 fixes written to 00-realm.yaml, 20-clients.yaml",
                        "  Still to fix: 2 (rules check for the details)");
        assertThat(FixLines.result(PLAIN, new FixResult(List.of("00-realm.yaml"), 1, 0)))
                .containsExactly("\u2714 1 fix written to 00-realm.yaml", "  Nothing left to fix");
    }
}
