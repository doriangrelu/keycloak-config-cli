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

import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import java.util.List;
import org.junit.jupiter.api.Test;

class DetailLinesTest {

    @Test
    void aPlainWordIsNotQuoted() {
        assertThat(DetailLines.key(new KeyPath(List.of("attributes", "team_1"))))
                .isEqualTo("attributes.team_1");
    }

    @Test
    void aSegmentWithADotAHyphenOrAPlaceholderIsQuoted() {
        assertThat(DetailLines.key(new KeyPath(List.of("attributes", "pkce.code.challenge.method"))))
                .isEqualTo("attributes.\"pkce.code.challenge.method\"");
        assertThat(DetailLines.key(new KeyPath(List.of("clientRoles", "shop-web"))))
                .isEqualTo("clientRoles.\"shop-web\"");
        assertThat(DetailLines.key(new KeyPath(List.of("clientRoles", "{{app}}"))))
                .isEqualTo("clientRoles.\"{{app}}\"");
    }

    @Test
    void aDoubleQuoteInsideASegmentIsEscaped() {
        assertThat(DetailLines.key(new KeyPath(List.of("attributes", "say \"hi\""))))
                .isEqualTo("attributes.\"say \\\"hi\\\"\"");
    }
}
