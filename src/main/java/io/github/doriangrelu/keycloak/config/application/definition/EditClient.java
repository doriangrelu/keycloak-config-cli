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

import io.github.doriangrelu.keycloak.config.application.definition.port.Questions;
import io.github.doriangrelu.keycloak.config.application.definition.port.RealmDefinitions;
import io.github.doriangrelu.keycloak.config.domain.definition.ApplicationType;
import io.github.doriangrelu.keycloak.config.domain.definition.ClientDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.ClientUrls;
import io.github.doriangrelu.keycloak.config.domain.definition.Defined;
import io.github.doriangrelu.keycloak.config.domain.definition.RealmDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Edits a client by guided questions (ADR-008): every question proposes the current value, so an empty answer keeps it.
 * The id is never asked, and the attributes are kept. A custom client, whose flows match no application type, is only
 * asked its common fields: its type, flows, secret and URLs stay as they are. A SPA or a web application is asked
 * its URLs, and a web application also where Keycloak calls its server; a service or an API is offered the removal of
 * its redirect URIs and web origins, which it keeps by default.
 */
public final class EditClient {

    static final String REMOVE_URIS =
            "Remove its redirect URIs and web origins? A service or an API logs nobody in through a browser";

    private final RealmDefinitions definitions;
    private final SaveElement saveElement;

    public EditClient(final RealmDefinitions definitions, final SaveElement saveElement) {
        this.definitions = Objects.requireNonNull(definitions, "definitions");
        this.saveElement = Objects.requireNonNull(saveElement, "saveElement");
    }

    /**
     * @param given the answers already given, which are not asked; its id and URL are ignored
     * @return the file written, with what the rules say about the client
     * @throws UnknownRealmFolderException when the folder is not a realm of the shell
     * @throws UnknownClientException when no client of the realm has this id
     * @throws CustomClientTypeException when a type is given for a custom client
     * @throws RuleViolationException when the client fails a required rule: nothing is written
     * @throws MissingAnswerException when an answer is missing and cannot be asked
     */
    public SaveResult edit(
            final String folder, final String clientId, final ClientAnswers given, final Questions questions) {
        RealmDefinition realm =
                this.definitions.load(folder).orElseThrow(() -> new UnknownRealmFolderException(folder));
        Defined<ClientDefinition> existing =
                realm.client(clientId).orElseThrow(() -> new UnknownClientException(clientId));
        ClientDefinition current = existing.definition();
        boolean custom = current.applicationType() == ApplicationType.CUSTOM;
        if (custom && given.type().isPresent()) {
            throw new CustomClientTypeException(clientId);
        }
        if (custom && given.secret().isPresent()) {
            throw SecretNotAllowedException.forCustomClient();
        }
        Optional<TemplatedValue> name = given.name().or(() -> questions.askOptionalValue("Name", current.name()));
        Optional<TemplatedValue> description =
                given.description().or(() -> questions.askOptionalValue("Description", current.description()));
        ApplicationType type = custom ? ApplicationType.CUSTOM : typeOf(current, given, questions);
        if (type == ApplicationType.SPA && given.secret().isPresent()) {
            throw SecretNotAllowedException.forSpa();
        }
        boolean browser = type == ApplicationType.SPA || type == ApplicationType.WEB_APPLICATION;
        boolean server = type == ApplicationType.WEB_APPLICATION;
        ClientUrls urls = current.urls();
        ClientUrlAnswers givenUrls = given.urls();
        Optional<TemplatedValue> rootUrl = browser
                ? givenUrls.rootUrl().or(() -> questions.askOptionalValue("Root URL", urls.rootUrl()))
                : urls.rootUrl();
        Optional<TemplatedValue> baseUrl = browser
                ? givenUrls.baseUrl().or(() -> questions.askOptionalValue("Base URL", urls.baseUrl()))
                : urls.baseUrl();
        List<TemplatedValue> redirectUris;
        List<TemplatedValue> webOrigins;
        List<TemplatedValue> postLogoutRedirectUris = urls.postLogoutRedirectUris();
        if (custom || browser) {
            redirectUris =
                    given.redirectUris().orElseGet(() -> questions.askValues("Redirect URIs", current.redirectUris()));
            if (browser) {
                postLogoutRedirectUris = givenUrls
                        .postLogoutRedirectUris()
                        .orElseGet(
                                () -> questions.askValues("Post logout redirect URIs", urls.postLogoutRedirectUris()));
            }
            webOrigins = given.webOrigins().orElseGet(() -> questions.askValues("Web origins", current.webOrigins()));
        } else {
            // A service or an API logs nobody in through a browser: its URIs are offered for removal, kept by default
            boolean offered = given.redirectUris().isEmpty()
                    && given.webOrigins().isEmpty()
                    && (!current.redirectUris().isEmpty()
                            || !current.webOrigins().isEmpty());
            boolean remove = offered && questions.confirm(REMOVE_URIS, false);
            redirectUris = given.redirectUris().orElse(remove ? List.of() : current.redirectUris());
            webOrigins = given.webOrigins().orElse(remove ? List.of() : current.webOrigins());
        }
        Optional<TemplatedValue> frontchannelLogoutUrl = browser
                ? givenUrls
                        .frontchannelLogoutUrl()
                        .or(() -> questions.askOptionalValue("Front-channel logout URL", urls.frontchannelLogoutUrl()))
                : urls.frontchannelLogoutUrl();
        Optional<TemplatedValue> backchannelLogoutUrl = server
                ? givenUrls
                        .backchannelLogoutUrl()
                        .or(() -> questions.askOptionalValue("Back-channel logout URL", urls.backchannelLogoutUrl()))
                : urls.backchannelLogoutUrl();
        Optional<TemplatedValue> adminUrl = server
                ? givenUrls.adminUrl().or(() -> questions.askOptionalValue("Admin URL", urls.adminUrl()))
                : urls.adminUrl();
        ClientUrls editedUrls = new ClientUrls(
                rootUrl, baseUrl, adminUrl, postLogoutRedirectUris, frontchannelLogoutUrl, backchannelLogoutUrl);
        Optional<TemplatedValue> secret = current.secret();
        if (!custom) {
            secret = type == ApplicationType.SPA ? Optional.empty() : secretOf(current, given, questions);
        }
        ClientDefinition client = new ClientDefinition(
                current.clientId(),
                name,
                description,
                type,
                redirectUris,
                webOrigins,
                current.attributes(),
                secret,
                custom ? current.urls() : editedUrls);
        return this.saveElement.save(folder, client, Optional.of(existing.origin()), true);
    }

    private static ApplicationType typeOf(
            final ClientDefinition current, final ClientAnswers given, final Questions questions) {
        return given.type()
                .orElseGet(() -> questions.choose(
                        "Application type", ClientQuestions.TYPES, Optional.of(current.applicationType())));
    }

    private static Optional<TemplatedValue> secretOf(
            final ClientDefinition current, final ClientAnswers given, final Questions questions) {
        boolean wasConfidential = current.applicationType() != ApplicationType.SPA;
        Optional<Boolean> proposedChoice = current.secret().isPresent()
                ? Optional.of(true)
                : wasConfidential ? Optional.of(false) : Optional.empty();
        SecretAnswer answer = given.secret()
                .orElseGet(() ->
                        ClientQuestions.askSecret(current.clientId(), current.secret(), proposedChoice, questions));
        return answer instanceof SecretAnswer.Variable variable ? Optional.of(variable.value()) : Optional.empty();
    }
}
