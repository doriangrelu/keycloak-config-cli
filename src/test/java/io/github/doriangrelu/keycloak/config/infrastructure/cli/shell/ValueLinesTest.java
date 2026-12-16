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

import io.github.doriangrelu.keycloak.config.domain.definition.WrittenValue;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ValueLinesTest {

    @Test
    void aTextIsShownAsWritten() {
        assertThat(ValueLines.of(new WrittenValue.Text("{{shopUrl}}"), false)).containsExactly("{{shopUrl}}");
    }

    @Test
    void textsAreJoinedByCommas() {
        assertThat(ValueLines.of(new WrittenValue.Texts(List.of("a", "b")), false))
                .containsExactly("a, b");
    }

    @Test
    void noTextIsAnEmptyList() {
        assertThat(ValueLines.of(new WrittenValue.Texts(List.of()), false)).containsExactly("[]");
    }

    @Test
    void itemsAreSummedUpWithoutFull() {
        assertThat(ValueLines.of(new WrittenValue.Items(List.of(Map.of("name", "a"))), false))
                .containsExactly("1 item (--full to show them)");
        assertThat(ValueLines.of(new WrittenValue.Items(List.of(Map.of("name", "a"), Map.of("name", "b"))), false))
                .containsExactly("2 items (--full to show them)");
    }

    @Test
    void noItemIsAnEmptyListEvenWithoutFull() {
        assertThat(ValueLines.of(new WrittenValue.Items(List.of()), false)).containsExactly("[]");
        assertThat(ValueLines.of(new WrittenValue.Items(List.of()), true)).containsExactly("[]");
    }

    @Test
    void fullShowsEachItemAsABlockIndentedByLevel() {
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("claim.name", "sig");
        config.put("client.secret", "(hidden)");
        Map<String, Object> mapper = new LinkedHashMap<>();
        mapper.put("name", "signer");
        mapper.put("config", config);
        mapper.put("scopes", List.of("a", "b"));
        mapper.put("empty", List.of());
        mapper.put("none", null);
        Map<String, Object> second = new LinkedHashMap<>();
        second.put("name", "audience");
        second.put("rules", List.of(Map.of("id", "x")));

        assertThat(ValueLines.of(new WrittenValue.Items(List.of(mapper, second, "plain")), true))
                .containsExactly(
                        "- name: signer",
                        "  config:",
                        "    claim.name: sig",
                        "    client.secret: (hidden)",
                        "  scopes:",
                        "    - a",
                        "    - b",
                        "  empty: []",
                        "  none: null",
                        "- name: audience",
                        "  rules:",
                        "    - id: x",
                        "- plain");
    }

    @Test
    void anEmptyObjectIsShownAsBraces() {
        Map<String, Object> mapper = new LinkedHashMap<>();
        mapper.put("config", Map.of());

        assertThat(ValueLines.of(new WrittenValue.Items(List.of(mapper, Map.of())), true))
                .containsExactly("- config: {}", "- {}");
    }
}
