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

package io.github.doriangrelu.keycloak.config.domain.definition.diff;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ElementDiffTest {

    private static final ComparableKeys NONE = keys();

    private static KeyPath k(final String text) {
        return KeyPath.parse(text);
    }

    private static ComparableValue s(final String text) {
        return new ComparableValue.Scalar(text);
    }

    private static ComparableValue set(final String... values) {
        return new ComparableValue.Values(List.of(values), false);
    }

    private static ComparableKeys keys(final Object... pairs) {
        Map<KeyPath, ComparableValue> map = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            map.put(k((String) pairs[i]), (ComparableValue) pairs[i + 1]);
        }
        return new ComparableKeys(map);
    }

    @Test
    void aDefaultInTheFilesIsNotMissingFromKeycloak() {
        ComparableKeys files = keys("publicClient", s("false"));
        ComparableKeys raw = keys("publicClient", s("false"));

        ElementDiff diff = ElementDiff.compare(files, raw, NONE);

        assertThat(diff.noDifference()).isTrue();
        assertThat(diff.onlyInFiles()).isEmpty();
        assertThat(diff.different()).isEmpty();
    }

    @Test
    void aKeyConfiguredOnlyInKeycloakIsListed() {
        ComparableKeys normalized = keys("frontchannelLogout", s("true"));

        ElementDiff diff = ElementDiff.compare(NONE, normalized, normalized);

        assertThat(diff.onlyInKeycloak()).hasSize(1);
        assertThat(diff.onlyInKeycloak().get(0).key()).isEqualTo(k("frontchannelLogout"));
        assertThat(diff.onlyInKeycloak().get(0).value()).isEqualTo(s("true"));
    }

    @Test
    void aKeyOnlyInKeycloakRawButNotNormalizedIsNotListed() {
        ComparableKeys raw = keys("publicClient", s("false"));

        ElementDiff diff = ElementDiff.compare(NONE, raw, NONE);

        assertThat(diff.noDifference()).isTrue();
    }

    @Test
    void aKeyOnlyInTheFilesIsListed() {
        ComparableKeys files = keys("attributes.\"pkce.code.challenge.method\"", s("S256"));

        ElementDiff diff = ElementDiff.compare(files, NONE, NONE);

        assertThat(diff.onlyInFiles()).hasSize(1);
        assertThat(diff.onlyInFiles().get(0).key().toString()).isEqualTo("attributes.\"pkce.code.challenge.method\"");
    }

    @Test
    void differentValuesShowBothSides() {
        ComparableKeys files = keys("name", s("a"));
        ComparableKeys raw = keys("name", s("b"));

        ElementDiff diff = ElementDiff.compare(files, raw, raw);

        assertThat(diff.different()).hasSize(1);
        assertThat(diff.different().get(0).files()).isEqualTo(s("a"));
        assertThat(diff.different().get(0).keycloak()).isEqualTo(s("b"));
        assertThat(diff.onlyInKeycloak()).isEmpty();
    }

    @Test
    void unorderedListsIgnoreOrder() {
        ComparableKeys files = keys("redirectUris", set("a", "b"));
        ComparableKeys raw = keys("redirectUris", set("b", "a"));

        assertThat(ElementDiff.compare(files, raw, raw).noDifference()).isTrue();
    }

    @Test
    void orderedListsKeepOrder() {
        ComparableKeys files = keys("x", new ComparableValue.Values(List.of("a", "b"), true));
        ComparableKeys raw = keys("x", new ComparableValue.Values(List.of("b", "a"), true));

        assertThat(ElementDiff.compare(files, raw, raw).different()).hasSize(1);
    }

    @Test
    void blocksCompareByCanonicalForm() {
        ComparableKeys files = keys("protocolMappers", new ComparableValue.Block("[{\"name\":\"a\"}]"));
        ComparableKeys raw = keys("protocolMappers", new ComparableValue.Block("[{\"name\":\"a\"}]"));

        assertThat(ElementDiff.compare(files, raw, raw).noDifference()).isTrue();
    }

    @Test
    void aBlockDifferenceSaysDifferent() {
        ComparableKeys files = keys("protocolMappers", new ComparableValue.Block("[1]"));
        ComparableKeys raw = keys("protocolMappers", new ComparableValue.Block("[2]"));

        ElementDiff diff = ElementDiff.compare(files, raw, raw);

        assertThat(diff.lines(ElementRef.client("shop"), "t", "f"))
                .containsExactly(
                        "Client 'shop' on t, compared with the files of 'f':",
                        "Different:",
                        "  protocolMappers: different");
    }

    @Test
    void aSecretIsNeverComparedNorShown() {
        ComparableValue secret = new ComparableValue.Secret();
        ElementDiff filesSide =
                ElementDiff.compare(keys("secret", secret), keys("secret", s("real")), keys("secret", s("real")));
        ElementDiff keycloakSide =
                ElementDiff.compare(keys("secret", s("typed")), keys("secret", secret), keys("secret", secret));

        for (ElementDiff diff : List.of(filesSide, keycloakSide)) {
            assertThat(diff.notCompared()).hasSize(1);
            assertThat(diff.onlyInKeycloak()).isEmpty();
            assertThat(diff.onlyInFiles()).isEmpty();
            assertThat(diff.different()).isEmpty();
            String output = String.join("\n", diff.lines(ElementRef.client("c"), "t", "f"));
            assertThat(output)
                    .contains("  secret (a secret)")
                    .doesNotContain("real")
                    .doesNotContain("typed");
        }
    }

    @Test
    void aSecretOnlyInKeycloakIsListedWithoutItsValue() {
        ComparableKeys raw = keys("secret", new ComparableValue.Secret());

        ElementDiff diff = ElementDiff.compare(NONE, raw, raw);

        assertThat(diff.lines(ElementRef.client("c"), "t", "f"))
                .containsExactly(
                        "Client 'c' on t, compared with the files of 'f':",
                        "In Keycloak, not in the files:",
                        "  secret: (a secret)");
    }

    @Test
    void anUnresolvedVariableIsNotCompared() {
        ComparableKeys files = keys("rootUrl", new ComparableValue.Unresolved("host"));
        ComparableKeys raw = keys("rootUrl", s("https://x"));

        ElementDiff diff = ElementDiff.compare(files, raw, raw);

        assertThat(diff.different()).isEmpty();
        assertThat(diff.lines(ElementRef.client("c"), "t", "f"))
                .contains("Not compared:", "  rootUrl (variable 'host' has no value)");
    }

    @Test
    void anUnresolvedVariableAbsentFromKeycloakIsNotListedAsOnlyInFiles() {
        ComparableKeys files = keys("rootUrl", new ComparableValue.Unresolved("host"));

        ElementDiff diff = ElementDiff.compare(files, NONE, NONE);

        assertThat(diff.onlyInFiles()).isEmpty();
        assertThat(diff.notCompared()).hasSize(1);
    }

    @Test
    void noDifferenceSaysSo() {
        ElementDiff diff = ElementDiff.compare(NONE, NONE, NONE);

        assertThat(diff.lines(ElementRef.realm("demo"), "http://kc", "realms"))
                .containsExactly("Realm 'demo' on http://kc, compared with the files of 'realms':", "No difference");
    }

    @Test
    void linesMatchTheExpectedOutput() {
        ComparableKeys files = keys(
                "redirectUris",
                set("https://shop/*"),
                "protocolMappers",
                new ComparableValue.Block("[1]"),
                "secret",
                new ComparableValue.Secret(),
                "attributes.\"pkce.code.challenge.method\"",
                s("S256"));
        ComparableKeys raw = keys(
                "redirectUris",
                set("https://shop/*", "http://localhost/*"),
                "protocolMappers",
                new ComparableValue.Block("[2]"),
                "secret",
                new ComparableValue.Secret(),
                "frontchannelLogout",
                s("true"));

        List<String> lines =
                ElementDiff.compare(files, raw, raw).lines(ElementRef.client("shop"), "<cible>", "<dossier>");

        assertThat(String.join("\n", lines)).isEqualTo("""
                        Client 'shop' on <cible>, compared with the files of '<dossier>':
                        In Keycloak, not in the files:
                          frontchannelLogout: true
                        In the files, not in Keycloak:
                          attributes."pkce.code.challenge.method": S256
                        Different:
                          protocolMappers: different
                          redirectUris: files [https://shop/*] | Keycloak [https://shop/*, http://localhost/*]
                        Not compared:
                          secret (a secret)""");
    }

    @Test
    void sectionsAreSortedByKey() {
        ComparableKeys normalized = keys("zeta", s("1"), "alpha", s("2"), "mid", s("3"));

        ElementDiff diff = ElementDiff.compare(NONE, normalized, normalized);

        assertThat(diff.lines(ElementRef.realmRole("r"), "t", "f"))
                .containsExactly(
                        "Role 'r' on t, compared with the files of 'f':",
                        "In Keycloak, not in the files:",
                        "  alpha: 2",
                        "  mid: 3",
                        "  zeta: 1");
    }

    @Test
    void headersNameTheElement() {
        assertThat(ElementRef.clientRole("y", "x").label()).isEqualTo("Role 'x' of client 'y'");
        assertThat(ElementRef.group("/a/b").label()).isEqualTo("Group '/a/b'");
        assertThat(ElementRef.realm("demo").label()).isEqualTo("Realm 'demo'");
    }

    @Test
    void aKeycloakUnresolvedValueIsPrintedAsASecret() {
        ComparableKeys raw = keys("secret", new ComparableValue.Unresolved("topSecretName"));

        String output = String.join("\n", ElementDiff.compare(NONE, raw, raw).lines(ElementRef.client("c"), "t", "f"));

        assertThat(output).contains("  secret: (a secret)").doesNotContain("topSecretName");
    }

    @Test
    void aScalarNeverEqualsAList() {
        ComparableKeys files = keys("x", s("a"));
        ComparableKeys raw = keys("x", set("a"));

        assertThat(ElementDiff.compare(files, raw, raw).different()).hasSize(1);
    }

    private static ComparableValue items(final String... identifiers) {
        return ComparableValue.Block.of(List.of(identifiers).stream()
                .map(id -> new ComparableValue.Block.Item(id, "{\"alias\":\"" + id + "\"}"))
                .toList());
    }

    @Test
    void anItemOfKeycloakNeitherInTheFilesNorInTheNormalizedViewIsLeftOut() {
        ComparableKeys files = keys("authenticationFlows", items("custom"));
        ComparableKeys raw = keys("authenticationFlows", items("browser", "custom", "direct grant"));
        ComparableKeys normalized = keys("authenticationFlows", items("custom"));

        assertThat(ElementDiff.compare(files, raw, normalized).noDifference()).isTrue();
    }

    @Test
    void anItemOfTheNormalizedViewMissingFromTheFilesIsADifference() {
        ComparableKeys files = keys("authenticationFlows", items("custom"));
        ComparableKeys raw = keys("authenticationFlows", items("browser", "custom", "direct grant"));
        ComparableKeys normalized = keys("authenticationFlows", items("browser", "custom"));

        assertThat(ElementDiff.compare(files, raw, normalized).different())
                .extracting(ElementDiff.Difference::key)
                .containsExactly(k("authenticationFlows"));
    }

    @Test
    void anItemOfTheFilesMissingFromKeycloakIsADifference() {
        ComparableKeys files = keys("authenticationFlows", items("custom", "other"));
        ComparableKeys raw = keys("authenticationFlows", items("browser", "custom"));

        assertThat(ElementDiff.compare(files, raw, NONE).different()).hasSize(1);
    }

    @Test
    void anItemChangedInKeycloakIsADifference() {
        ComparableKeys files = keys("authenticationFlows", items("custom"));
        ComparableKeys raw = keys(
                "authenticationFlows",
                ComparableValue.Block.of(List.of(
                        new ComparableValue.Block.Item("browser", "{}"),
                        new ComparableValue.Block.Item("custom", "{\"changed\":true}"))));

        assertThat(ElementDiff.compare(files, raw, NONE).different()).hasSize(1);
    }

    @Test
    void anItemizedBlockHasTheCanonicalFormOfItsItems() {
        assertThat(items("a", "b")).isEqualTo(new ComparableValue.Block("[{\"alias\":\"a\"},{\"alias\":\"b\"}]"));
    }

    private static ComparableValue.Block.Item item(final String id, final Map<String, String> leaves) {
        return new ComparableValue.Block.Item(id, id + leaves, leaves);
    }

    @Test
    void anObjectOfTheFilesIsKeycloaksWhenEveryLeafItWritesIs() {
        ComparableKeys files = keys("authorizationSettings", ComparableValue.Block.object("f", Map.of("a", "1")));
        ComparableKeys raw =
                keys("authorizationSettings", ComparableValue.Block.object("k", Map.of("a", "1", "b", "2")));

        assertThat(ElementDiff.compare(files, raw, NONE).noDifference()).isTrue();
    }

    @Test
    void aLeafOfAnObjectWithAnotherValueOrMissingFromKeycloakIsADifference() {
        ComparableKeys files = keys("authorizationSettings", ComparableValue.Block.object("f", Map.of("a", "1")));
        ComparableKeys changed =
                keys("authorizationSettings", ComparableValue.Block.object("k", Map.of("a", "2", "b", "2")));
        ComparableKeys missing = keys("authorizationSettings", ComparableValue.Block.object("k", Map.of("b", "2")));

        assertThat(ElementDiff.compare(files, changed, NONE).different()).hasSize(1);
        assertThat(ElementDiff.compare(files, missing, NONE).different()).hasSize(1);
    }

    @Test
    void anItemIsKeycloaksWhenEveryLeafItWritesIs() {
        ComparableKeys files = keys(
                "protocolMappers",
                ComparableValue.Block.of(List.of(item("audience", Map.of("protocolMapper", "aud")))));
        ComparableKeys raw = keys(
                "protocolMappers",
                ComparableValue.Block.of(
                        List.of(item("audience", Map.of("protocolMapper", "aud", "consentRequired", "false")))));

        assertThat(ElementDiff.compare(files, raw, raw).noDifference()).isTrue();
    }

    @Test
    void aLeafOfAnItemChangedInKeycloakIsADifference() {
        ComparableKeys files = keys(
                "protocolMappers",
                ComparableValue.Block.of(List.of(item("audience", Map.of("protocolMapper", "aud")))));
        ComparableKeys raw = keys(
                "protocolMappers",
                ComparableValue.Block.of(
                        List.of(item("audience", Map.of("protocolMapper", "other", "consentRequired", "false")))));

        assertThat(ElementDiff.compare(files, raw, raw).different()).hasSize(1);
    }
}
