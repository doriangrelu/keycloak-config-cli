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

package io.github.doriangrelu.keycloak.config.infrastructure.source.definition;

import io.github.doriangrelu.keycloak.config.domain.definition.ApplicationType;
import io.github.doriangrelu.keycloak.config.domain.definition.ClientDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.ClientFlows;
import io.github.doriangrelu.keycloak.config.domain.definition.ClientUrls;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** The keys of a client in the export format of Keycloak, and the editing model (ADR-008). */
final class ClientKeys {

    static final String POST_LOGOUT_REDIRECT_URIS = "post.logout.redirect.uris";
    static final String FRONTCHANNEL_LOGOUT_URL = "frontchannel.logout.url";
    static final String BACKCHANNEL_LOGOUT_URL = "backchannel.logout.url";

    /** The attributes that hold URLs: they are read and written as such, not as attributes. */
    private static final Set<String> URL_ATTRIBUTES =
            Set.of(POST_LOGOUT_REDIRECT_URIS, FRONTCHANNEL_LOGOUT_URL, BACKCHANNEL_LOGOUT_URL);

    /** How Keycloak separates the post logout redirect URIs in their attribute. */
    private static final String URI_SEPARATOR = "##";

    private ClientKeys() {}

    static ClientDefinition read(final TreeObject client) {
        ApplicationType type = ApplicationType.deduce(client::text);
        // A client may be given by name only: its name is then how it is known
        String clientId = client.text("clientId").or(() -> client.text("name")).orElse("");
        Map<String, TemplatedValue> attributes = new LinkedHashMap<>();
        Map<String, String> written = client.textEntries("attributes");
        written.forEach((key, value) -> {
            if (!URL_ATTRIBUTES.contains(key)) {
                attributes.put(key, TemplatedValue.of(value));
            }
        });
        ClientUrls urls = new ClientUrls(
                optional(client, "rootUrl"),
                optional(client, "baseUrl"),
                optional(client, "adminUrl"),
                Optional.ofNullable(written.get(POST_LOGOUT_REDIRECT_URIS)).stream()
                        .flatMap(value -> splitUris(value).stream())
                        .filter(uri -> !uri.isBlank())
                        .map(TemplatedValue::of)
                        .toList(),
                Optional.ofNullable(written.get(FRONTCHANNEL_LOGOUT_URL)).map(TemplatedValue::of),
                Optional.ofNullable(written.get(BACKCHANNEL_LOGOUT_URL)).map(TemplatedValue::of));
        return new ClientDefinition(
                TemplatedValue.of(clientId),
                optional(client, "name"),
                optional(client, "description"),
                type,
                client.texts("redirectUris").stream().map(TemplatedValue::of).toList(),
                client.texts("webOrigins").stream().map(TemplatedValue::of).toList(),
                attributes,
                optional(client, "secret"),
                urls);
    }

    /**
     * Writes the keys the editing model manages; the other keys of the client stay. The flows of a custom client are
     * left as they are, and {@code bearerOnly} is never written.
     */
    static void write(final ClientDefinition client, final TreeObject object) {
        object.setText("clientId", client.clientId());
        setOrRemove(object, "name", client.name());
        setOrRemove(object, "description", client.description());
        setOrRemove(object, "secret", client.secret());
        if (client.applicationType() != ApplicationType.CUSTOM) {
            ClientFlows flows = ClientFlows.of(client.applicationType());
            ClientFlows defaults = ClientFlows.KEYCLOAK_DEFAULTS;
            setFlow(object, "publicClient", flows.publicClient(), defaults.publicClient());
            setFlow(object, "standardFlowEnabled", flows.standardFlow(), defaults.standardFlow());
            setFlow(object, "implicitFlowEnabled", flows.implicitFlow(), defaults.implicitFlow());
            setFlow(object, "directAccessGrantsEnabled", flows.directAccessGrants(), defaults.directAccessGrants());
            setFlow(object, "serviceAccountsEnabled", flows.serviceAccounts(), defaults.serviceAccounts());
        }
        setOrRemove(object, "redirectUris", client.redirectUris());
        setOrRemove(object, "webOrigins", client.webOrigins());
        if (!client.attributes().isEmpty()) {
            TreeObject attributes = object.objectOrCreate("attributes");
            client.attributes().forEach(attributes::setText);
        }
        writeUrls(client.urls(), object);
    }

    /** The post logout redirect URIs of their attribute: a separator inside a placeholder does not split them. */
    private static List<String> splitUris(final String value) {
        List<String> uris = new ArrayList<>();
        int depth = 0;
        int start = 0;
        int i = 0;
        while (i < value.length()) {
            if (value.startsWith("{{", i)) {
                depth++;
                i += 2;
            } else if (depth > 0 && value.startsWith("}}", i)) {
                depth--;
                i += 2;
            } else if (depth == 0 && value.startsWith(URI_SEPARATOR, i)) {
                uris.add(value.substring(start, i));
                i += URI_SEPARATOR.length();
                start = i;
            } else {
                i++;
            }
        }
        uris.add(value.substring(start));
        return uris;
    }

    /**
     * Writes the URLs, and turns the front-channel logout on when its URL is written or changed: an unchanged file
     * stays as it is, and so does the front-channel logout without URL. An attributes object left empty is removed.
     */
    private static void writeUrls(final ClientUrls urls, final TreeObject object) {
        setOrRemove(object, "rootUrl", urls.rootUrl());
        setOrRemove(object, "baseUrl", urls.baseUrl());
        setOrRemove(object, "adminUrl", urls.adminUrl());
        Optional<String> writtenFrontchannel =
                Optional.ofNullable(object.textEntries("attributes").get(FRONTCHANNEL_LOGOUT_URL));
        boolean frontchannelChanged = urls.frontchannelLogoutUrl()
                .filter(url -> !writtenFrontchannel.equals(Optional.of(url.raw())))
                .isPresent();
        if (frontchannelChanged && !object.bool("frontchannelLogout").orElse(false)) {
            object.setBool("frontchannelLogout", true);
        }
        Optional<TemplatedValue> postLogout = urls.postLogoutRedirectUris().isEmpty()
                ? Optional.empty()
                : Optional.of(TemplatedValue.of(urls.postLogoutRedirectUris().stream()
                        .map(TemplatedValue::raw)
                        .collect(Collectors.joining(URI_SEPARATOR))));
        boolean anyAttribute = postLogout.isPresent()
                || urls.frontchannelLogoutUrl().isPresent()
                || urls.backchannelLogoutUrl().isPresent();
        if (!anyAttribute && object.object("attributes").isEmpty()) {
            return;
        }
        TreeObject attributes = object.objectOrCreate("attributes");
        setOrRemove(attributes, POST_LOGOUT_REDIRECT_URIS, postLogout);
        setOrRemove(attributes, FRONTCHANNEL_LOGOUT_URL, urls.frontchannelLogoutUrl());
        setOrRemove(attributes, BACKCHANNEL_LOGOUT_URL, urls.backchannelLogoutUrl());
        if (attributes.keys().isEmpty()) {
            object.remove("attributes");
        }
    }

    /**
     * Writes a flow only when its effective value, as written or else the default of Keycloak, is not the one the type
     * needs: a file stays minimal, and a diff only shows what changes.
     */
    private static void setFlow(
            final TreeObject object, final String key, final boolean value, final boolean keycloakDefault) {
        if (object.bool(key).orElse(keycloakDefault) != value) {
            object.setBool(key, value);
        }
    }

    static void setOrRemove(final TreeObject object, final String key, final Optional<TemplatedValue> value) {
        value.ifPresentOrElse(text -> object.setText(key, text), () -> object.remove(key));
    }

    static void setOrRemove(final TreeObject object, final String key, final java.util.List<TemplatedValue> values) {
        if (values.isEmpty()) {
            object.remove(key);
        } else {
            object.setTexts(key, values);
        }
    }

    private static Optional<TemplatedValue> optional(final TreeObject object, final String key) {
        return object.text(key).map(TemplatedValue::of);
    }
}
