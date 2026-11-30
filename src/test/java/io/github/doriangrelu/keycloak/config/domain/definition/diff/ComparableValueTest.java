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

import java.util.List;
import org.junit.jupiter.api.Test;

class ComparableValueTest {

    @Test
    void scalarsAreWrittenAsYamlWouldWriteThem() {
        assertThat(new ComparableValue.Scalar("true").display()).isEqualTo("true");
        assertThat(new ComparableValue.Scalar("https://shop/*").display()).isEqualTo("https://shop/*");
        assertThat(new ComparableValue.Scalar("").display()).isEqualTo("\"\"");
        assertThat(new ComparableValue.Scalar("a: b").display()).isEqualTo("\"a: b\"");
        assertThat(new ComparableValue.Scalar(" x").display()).isEqualTo("\" x\"");
    }

    @Test
    void listsAreWrittenOnOneLine() {
        assertThat(new ComparableValue.Values(List.of("a", "b"), false).display())
                .isEqualTo("[a, b]");
        assertThat(new ComparableValue.Values(List.of(), false).display()).isEqualTo("[]");
        assertThat(new ComparableValue.Values(List.of("a, b", ""), true).display())
                .isEqualTo("[\"a, b\", \"\"]");
    }

    @Test
    void aBlockAndASecretShowNoContent() {
        assertThat(new ComparableValue.Block("{\"a\":1}").display()).isEqualTo("(block)");
        assertThat(new ComparableValue.Secret().display()).isEqualTo("(a secret)");
    }

    @Test
    void unorderedListsAreEqualAsSets() {
        assertThat(new ComparableValue.Values(List.of("a", "b"), false))
                .isEqualTo(new ComparableValue.Values(List.of("b", "a"), false))
                .hasSameHashCodeAs(new ComparableValue.Values(List.of("b", "a"), false));
        assertThat(new ComparableValue.Values(List.of("a", "b"), true))
                .isNotEqualTo(new ComparableValue.Values(List.of("b", "a"), true));
        assertThat(new ComparableValue.Values(List.of("a"), false)).isNotEqualTo(new ComparableValue.Scalar("a"));
    }

    @Test
    void unorderedListsIgnoreDuplicates() {
        assertThat(new ComparableValue.Values(List.of("a", "a", "b"), false))
                .isEqualTo(new ComparableValue.Values(List.of("a", "b"), false));
    }

    @Test
    void tabsAndCarriageReturnsAreQuoted() {
        assertThat(new ComparableValue.Scalar("a\tb").display()).isEqualTo("\"a\\tb\"");
        assertThat(new ComparableValue.Scalar("a\rb").display()).isEqualTo("\"a\\rb\"");
    }

    @Test
    void blocksAreEqualByCanonicalForm() {
        assertThat(new ComparableValue.Block("x")).isEqualTo(new ComparableValue.Block("x"));
        assertThat(new ComparableValue.Block("x")).isNotEqualTo(new ComparableValue.Block("y"));
    }
}
