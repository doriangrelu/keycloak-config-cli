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
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A client as the shell edits it (ADR-008). The options of Keycloak that follow from the type are not fields: they are
 * written from {@link ClientFlows#of(ApplicationType)}.
 *
 * @param attributes the attributes the shell manages, such as {@code pkce.code.challenge.method}
 * @param secret the secret of the client as written, which the model does not validate
 * @param urls the URLs of the client
 */
public record ClientDefinition(
        TemplatedValue clientId,
        Optional<TemplatedValue> name,
        Optional<TemplatedValue> description,
        ApplicationType applicationType,
        List<TemplatedValue> redirectUris,
        List<TemplatedValue> webOrigins,
        Map<String, TemplatedValue> attributes,
        Optional<TemplatedValue> secret,
        ClientUrls urls)
        implements ElementDefinition {

    public ClientDefinition {
        Objects.requireNonNull(clientId, "clientId");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(applicationType, "applicationType");
        Objects.requireNonNull(secret, "secret");
        Objects.requireNonNull(urls, "urls");
        redirectUris = List.copyOf(redirectUris);
        webOrigins = List.copyOf(webOrigins);
        attributes = Map.copyOf(attributes);
    }

    /** A client without URLs. */
    public ClientDefinition(
            final TemplatedValue clientId,
            final Optional<TemplatedValue> name,
            final Optional<TemplatedValue> description,
            final ApplicationType applicationType,
            final List<TemplatedValue> redirectUris,
            final List<TemplatedValue> webOrigins,
            final Map<String, TemplatedValue> attributes,
            final Optional<TemplatedValue> secret) {
        this(
                clientId,
                name,
                description,
                applicationType,
                redirectUris,
                webOrigins,
                attributes,
                secret,
                ClientUrls.none());
    }

    @Override
    public ElementType type() {
        return ElementType.CLIENT;
    }
}
