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

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ClientUrlsTest {

    @Test
    void noneHasNoUrl() {
        ClientUrls none = ClientUrls.none();

        assertThat(none.rootUrl()).isEmpty();
        assertThat(none.baseUrl()).isEmpty();
        assertThat(none.adminUrl()).isEmpty();
        assertThat(none.postLogoutRedirectUris()).isEmpty();
        assertThat(none.frontchannelLogoutUrl()).isEmpty();
        assertThat(none.backchannelLogoutUrl()).isEmpty();
    }

    @Test
    void thePostLogoutRedirectUrisAreCopied() {
        List<TemplatedValue> uris = new ArrayList<>(List.of(TemplatedValue.of("https://shop.example.org/*")));
        ClientUrls urls = new ClientUrls(
                Optional.empty(), Optional.empty(), Optional.empty(), uris, Optional.empty(), Optional.empty());

        uris.clear();

        assertThat(urls.postLogoutRedirectUris()).containsExactly(TemplatedValue.of("https://shop.example.org/*"));
    }

    @Test
    void aClientWithoutUrlsHasNone() {
        ClientDefinition client = new ClientDefinition(
                TemplatedValue.of("shop"),
                Optional.empty(),
                Optional.empty(),
                ApplicationType.SPA,
                List.of(),
                List.of(),
                java.util.Map.of(),
                Optional.empty());

        assertThat(client.urls()).isEqualTo(ClientUrls.none());
    }
}
