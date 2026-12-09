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

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The URLs of a client (ADR-013): where the application is, where to return after a logout, and where Keycloak calls it.
 *
 * @param rootUrl the URL of the application, to which the relative URLs are resolved
 * @param baseUrl where Keycloak links to the application, such as {@code /}
 * @param adminUrl where Keycloak calls the server of the application, such as for a back-channel logout
 * @param postLogoutRedirectUris where the application may return after a logout
 * @param frontchannelLogoutUrl the page the browser loads when the user logs out elsewhere
 * @param backchannelLogoutUrl where Keycloak tells the server of the application that a user logged out
 */
public record ClientUrls(
        Optional<TemplatedValue> rootUrl,
        Optional<TemplatedValue> baseUrl,
        Optional<TemplatedValue> adminUrl,
        List<TemplatedValue> postLogoutRedirectUris,
        Optional<TemplatedValue> frontchannelLogoutUrl,
        Optional<TemplatedValue> backchannelLogoutUrl) {

    public ClientUrls {
        Objects.requireNonNull(rootUrl, "rootUrl");
        Objects.requireNonNull(baseUrl, "baseUrl");
        Objects.requireNonNull(adminUrl, "adminUrl");
        postLogoutRedirectUris = List.copyOf(postLogoutRedirectUris);
        Objects.requireNonNull(frontchannelLogoutUrl, "frontchannelLogoutUrl");
        Objects.requireNonNull(backchannelLogoutUrl, "backchannelLogoutUrl");
    }

    /** No URL. */
    public static ClientUrls none() {
        return new ClientUrls(
                Optional.empty(), Optional.empty(), Optional.empty(), List.of(), Optional.empty(), Optional.empty());
    }
}
