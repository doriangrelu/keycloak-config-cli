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

import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The URLs of a client already given, such as by the options of a command: a given URL is not asked. An empty list of
 * post logout redirect URIs is given, and writes none.
 */
public record ClientUrlAnswers(
        Optional<TemplatedValue> rootUrl,
        Optional<TemplatedValue> baseUrl,
        Optional<TemplatedValue> adminUrl,
        Optional<List<TemplatedValue>> postLogoutRedirectUris,
        Optional<TemplatedValue> frontchannelLogoutUrl,
        Optional<TemplatedValue> backchannelLogoutUrl) {

    public ClientUrlAnswers {
        Objects.requireNonNull(rootUrl, "rootUrl");
        Objects.requireNonNull(baseUrl, "baseUrl");
        Objects.requireNonNull(adminUrl, "adminUrl");
        Objects.requireNonNull(postLogoutRedirectUris, "postLogoutRedirectUris");
        Objects.requireNonNull(frontchannelLogoutUrl, "frontchannelLogoutUrl");
        Objects.requireNonNull(backchannelLogoutUrl, "backchannelLogoutUrl");
    }

    /** No URL is given: each one is asked. */
    public static ClientUrlAnswers none() {
        return new ClientUrlAnswers(
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty(),
                Optional.empty());
    }
}
