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

import io.github.doriangrelu.keycloak.config.application.definition.port.RealmDefinitions;
import io.github.doriangrelu.keycloak.config.domain.definition.ClientDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.ClientFlows;
import io.github.doriangrelu.keycloak.config.domain.definition.ClientUrls;
import io.github.doriangrelu.keycloak.config.domain.definition.Defined;
import io.github.doriangrelu.keycloak.config.domain.definition.ElementDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.GroupDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.RealmDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.RoleDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import io.github.doriangrelu.keycloak.config.domain.definition.WrittenKeys;
import io.github.doriangrelu.keycloak.config.domain.definition.WrittenValue;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citation;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citations;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.CitingKind;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Mention;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ElementRef;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.ElementKeys;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Finding;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.RealmContext;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.RuleElement;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.RuleEngine;
import io.github.doriangrelu.keycloak.config.domain.environment.EnvironmentSelection;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The detail of a client, a role or a group (ADR-015): read from the files only, even when connected, its values as
 * written, never rendered, and its secrets masked. An element written in several files shows every position; its
 * fields, its other keys and its findings are read from the first copy that is not an environment file, else the
 * first copy.
 */
public final class ShowElement {

    private static final Set<KeyPath> CLIENT_FIELD_KEYS = Stream.concat(
                    Stream.of(
                            "clientId",
                            "name",
                            "description",
                            "rootUrl",
                            "baseUrl",
                            "adminUrl",
                            "redirectUris",
                            "webOrigins",
                            "secret",
                            "attributes.\"post.logout.redirect.uris\"",
                            "attributes.\"frontchannel.logout.url\"",
                            "attributes.\"backchannel.logout.url\""),
                    ClientFlows.KEYS.stream())
            .map(KeyPath::parse)
            .collect(Collectors.toUnmodifiableSet());
    private static final Set<KeyPath> ROLE_FIELD_KEYS = Set.of(
            KeyPath.parse("name"),
            KeyPath.parse("description"),
            KeyPath.parse("composite"),
            KeyPath.parse("clientRole"));
    private static final Set<KeyPath> GROUP_FIELD_KEYS =
            Set.of(KeyPath.parse("name"), KeyPath.parse("path"), KeyPath.parse("realmRoles"));
    private static final KeyPath REALM_COMPOSITES = KeyPath.parse("composites.realm");

    private final RealmDefinitions definitions;
    private final RuleBook rules;

    public ShowElement(final RealmDefinitions definitions, final RuleBook rules) {
        this.definitions = Objects.requireNonNull(definitions, "definitions");
        this.rules = Objects.requireNonNull(rules, "rules");
    }

    /**
     * @param clientId the id of the client, as written
     * @throws UnknownRealmFolderException when the folder is not a realm of the shell
     * @throws UnknownClientException when no client has this id
     */
    public ElementDetail client(final String folder, final String clientId) {
        RealmDefinition realm = open(folder);
        List<Defined<ClientDefinition>> copies = realm.clients().stream()
                .filter(defined -> defined.definition().clientId().raw().equals(clientId))
                .toList();
        if (copies.isEmpty()) {
            throw new UnknownClientException(clientId);
        }
        Defined<ClientDefinition> chosen = chosen(copies);
        ClientDefinition client = chosen.definition();
        ClientUrls urls = client.urls();
        List<ElementDetail.Shown> fields = new ArrayList<>();
        fields.add(new ElementDetail.Shown(
                "Type", new WrittenValue.Text(client.applicationType().label())));
        text(fields, "Name", "name", client.name());
        text(fields, "Description", "description", client.description());
        text(fields, "Root URL", "rootUrl", urls.rootUrl());
        text(fields, "Base URL", "baseUrl", urls.baseUrl());
        texts(fields, "Redirect URIs", "redirectUris", raws(client.redirectUris()));
        texts(
                fields,
                "Post logout redirect URIs",
                "attributes.\"post.logout.redirect.uris\"",
                raws(urls.postLogoutRedirectUris()));
        texts(fields, "Web origins", "webOrigins", raws(client.webOrigins()));
        text(
                fields,
                "Front-channel logout URL",
                "attributes.\"frontchannel.logout.url\"",
                urls.frontchannelLogoutUrl());
        text(fields, "Back-channel logout URL", "attributes.\"backchannel.logout.url\"", urls.backchannelLogoutUrl());
        text(fields, "Admin URL", "adminUrl", urls.adminUrl());
        text(fields, "Secret", "secret", client.secret());

        ElementRef element = ElementRef.client(clientId);
        List<ElementRef> cited = new ArrayList<>();
        cited.add(element);
        realm.roles().stream()
                .map(Defined::definition)
                .filter(role -> role.clientId().map(TemplatedValue::raw).equals(Optional.of(clientId)))
                .map(role -> role.name().raw())
                .distinct()
                .forEach(name -> cited.add(ElementRef.clientRole(clientId, name)));
        Citations citations = this.definitions.citations(folder);
        List<Mention> mentions = citations.mentioning(element).stream()
                .filter(mention -> mention.citing().kind() != CitingKind.CLIENT
                        || !mention.citing().name().equals(clientId))
                .toList();
        return detail(
                folder,
                realm,
                RuleElement.CLIENT,
                element,
                copies,
                chosen,
                fields,
                key -> CLIENT_FIELD_KEYS.contains(key),
                cited,
                citations,
                mentions);
    }

    /**
     * @param name the name of the role, as written
     * @param client the id, as written, of the client owning the role; empty for a realm role
     * @throws UnknownRealmFolderException when the folder is not a realm of the shell
     * @throws UnknownRoleException when no role of this owner has this name
     */
    public ElementDetail role(final String folder, final String name, final Optional<String> client) {
        RealmDefinition realm = open(folder);
        List<Defined<RoleDefinition>> copies = realm.roles().stream()
                .filter(defined -> defined.definition().name().raw().equals(name)
                        && defined.definition()
                                .clientId()
                                .map(TemplatedValue::raw)
                                .equals(client))
                .toList();
        if (copies.isEmpty()) {
            throw new UnknownRoleException(name, client);
        }
        Defined<RoleDefinition> chosen = chosen(copies);
        WrittenKeys written = written(folder, chosen.origin());
        List<ElementDetail.Shown> fields = new ArrayList<>();
        fields.add(new ElementDetail.Shown(
                "Owner",
                new WrittenValue.Text(
                        client.map(clientId -> "client " + clientId).orElse("realm"))));
        text(fields, "Description", "description", chosen.definition().description());
        List<String> composites = new ArrayList<>(raws(written.values().get(REALM_COMPOSITES)));
        written.values().forEach((key, value) -> {
            List<String> segments = key.segments();
            if (segments.size() == 3
                    && segments.get(0).equals("composites")
                    && segments.get(1).equals("client")) {
                raws(value).forEach(role -> composites.add(segments.get(2) + "/" + role));
            }
        });
        texts(fields, "Composites", "composites", composites);

        ElementRef element = client.map(clientId -> ElementRef.clientRole(clientId, name))
                .orElseGet(() -> ElementRef.realmRole(name));
        Citations citations = this.definitions.citations(folder);
        return detail(
                folder,
                realm,
                RuleElement.ROLE,
                element,
                copies,
                chosen,
                fields,
                key -> ROLE_FIELD_KEYS.contains(key) || key.segments().get(0).equals("composites"),
                List.of(element),
                citations,
                citations.mentioning(element));
    }

    /**
     * @param path the path of the group, such as {@code /a/b}
     * @throws UnknownRealmFolderException when the folder is not a realm of the shell
     * @throws UnknownGroupException when no group has this path
     */
    public ElementDetail group(final String folder, final String path) {
        RealmDefinition realm = open(folder);
        List<Defined<GroupDefinition>> copies = realm.groups().stream()
                .filter(defined -> defined.definition().path().equals(path))
                .toList();
        if (copies.isEmpty()) {
            throw new UnknownGroupException(path);
        }
        Defined<GroupDefinition> chosen = chosen(copies);
        WrittenKeys written = written(folder, chosen.origin());
        List<ElementDetail.Shown> fields = new ArrayList<>();
        fields.add(new ElementDetail.Shown("Path", new WrittenValue.Text(path)));
        texts(fields, "Realm roles", "realmRoles", raws(written.values().get(KeyPath.parse("realmRoles"))));
        List<String> clientRoles = new ArrayList<>();
        written.values().forEach((key, value) -> {
            List<String> segments = key.segments();
            if (segments.size() == 2 && segments.get(0).equals("clientRoles")) {
                raws(value).forEach(role -> clientRoles.add(segments.get(1) + "/" + role));
            }
        });
        texts(fields, "Client roles", "clientRoles", clientRoles);
        String prefix = path + "/";
        texts(
                fields,
                "Sub-groups",
                "subGroups",
                realm.groups().stream()
                        .map(defined -> defined.definition().path())
                        .filter(child -> child.startsWith(prefix)
                                && child.indexOf('/', prefix.length()) < 0
                                && child.length() > prefix.length())
                        .distinct()
                        .toList());

        ElementRef element = ElementRef.group(path);
        Citations citations = this.definitions.citations(folder);
        return detail(
                folder,
                realm,
                RuleElement.GROUP,
                element,
                copies,
                chosen,
                fields,
                key -> GROUP_FIELD_KEYS.contains(key) || key.segments().get(0).equals("clientRoles"),
                List.of(element),
                citations,
                citations.mentioning(element));
    }

    /**
     * The settings of a realm: the top-level keys of all its files, except the elements, with their values as written
     * and masked. A value written the same in several files is one setting held by all of them; different values are
     * different settings. Then the findings of the rules of the realm.
     *
     * @throws UnknownRealmFolderException when the folder is not a realm of the shell
     */
    public RealmSettings realm(final String folder) {
        RealmDefinition realm = open(folder);
        Map<KeyPath, Map<WrittenValue, List<String>>> byKey = new LinkedHashMap<>();
        this.definitions
                .realmWrittenKeys(folder)
                .forEach((file, written) -> written.values()
                        .forEach((key, value) -> byKey.computeIfAbsent(key, ignored -> new LinkedHashMap<>())
                                .computeIfAbsent(ShownValues.masked(key, value), ignored -> new ArrayList<>())
                                .add(file)));
        List<RealmSettings.Setting> settings = new ArrayList<>();
        byKey.forEach((key, values) ->
                values.forEach((value, files) -> settings.add(new RealmSettings.Setting(key, value, files))));
        ElementKeys keys = this.definitions.realmKeys(folder);
        RuleEngine engine = this.rules.engine();
        RealmContext context = new RealmContext(realm, Optional.empty(), this.rules.builtIns());
        return new RealmSettings(
                settings,
                engine.report(RuleElement.REALM, keys, context),
                engine.unverifiable(RuleElement.REALM, keys, context));
    }

    private RealmDefinition open(final String folder) {
        return this.definitions.load(folder).orElseThrow(() -> new UnknownRealmFolderException(folder));
    }

    private <T extends ElementDefinition> ElementDetail detail(
            final String folder,
            final RealmDefinition realm,
            final RuleElement ruleElement,
            final ElementRef element,
            final List<Defined<T>> copies,
            final Defined<T> chosen,
            final List<ElementDetail.Shown> fields,
            final Predicate<KeyPath> shownAsField,
            final List<ElementRef> cited,
            final Citations citations,
            final List<Mention> mentions) {
        List<ElementDetail.OtherKey> otherKeys = new ArrayList<>();
        written(folder, chosen.origin()).values().forEach((key, value) -> {
            if (!shownAsField.test(key)) {
                otherKeys.add(new ElementDetail.OtherKey(key, ShownValues.masked(key, value)));
            }
        });
        List<Finding> findings = List.of();
        List<Finding> unverifiable = List.of();
        ElementKeys keys = this.definitions.elementKeys(folder).get(chosen.origin());
        if (keys != null) {
            RuleEngine engine = this.rules.engine();
            RealmContext context = new RealmContext(realm, Optional.of(chosen.origin()), this.rules.builtIns());
            findings = engine.report(ruleElement, keys, context);
            unverifiable = engine.unverifiable(ruleElement, keys, context);
        }
        return new ElementDetail(
                element,
                copies.stream().map(Defined::origin).toList(),
                fields,
                otherKeys,
                citedBy(citations, cited, citations::of),
                citedBy(citations, cited, citations::possibly),
                mentions,
                findings,
                unverifiable);
    }

    /** The citations of any of the elements, in the order of the index. */
    private static List<Citation> citedBy(
            final Citations citations,
            final List<ElementRef> elements,
            final Function<ElementRef, List<Citation>> citationsOf) {
        Set<Citation> wanted = elements.stream()
                .flatMap(element -> citationsOf.apply(element).stream())
                .collect(Collectors.toSet());
        return citations.citations().stream().filter(wanted::contains).toList();
    }

    /** The first copy that is not an environment file ({@code <name>.<env>.<ext>}, ADR-012), else the first copy. */
    private static <T extends ElementDefinition> Defined<T> chosen(final List<Defined<T>> copies) {
        return copies.stream()
                .filter(copy ->
                        EnvironmentSelection.environmentOf(copy.origin().file()).isEmpty())
                .findFirst()
                .orElse(copies.getFirst());
    }

    private WrittenKeys written(final String folder, final Origin origin) {
        return this.definitions.writtenKeys(folder).getOrDefault(origin, WrittenKeys.empty());
    }

    private static void text(
            final List<ElementDetail.Shown> fields,
            final String label,
            final String key,
            final Optional<TemplatedValue> value) {
        value.ifPresent(present -> fields.add(new ElementDetail.Shown(
                label, ShownValues.masked(KeyPath.parse(key), new WrittenValue.Text(present.raw())))));
    }

    private static void texts(
            final List<ElementDetail.Shown> fields, final String label, final String key, final List<String> raws) {
        if (!raws.isEmpty()) {
            fields.add(new ElementDetail.Shown(
                    label, ShownValues.masked(KeyPath.parse(key), new WrittenValue.Texts(raws))));
        }
    }

    private static List<String> raws(final List<TemplatedValue> values) {
        return values.stream().map(TemplatedValue::raw).toList();
    }

    private static List<String> raws(final WrittenValue value) {
        return switch (value) {
            case null -> List.of();
            case WrittenValue.Text text -> List.of(text.raw());
            case WrittenValue.Texts texts -> texts.raws();
            case WrittenValue.Items items -> List.of();
        };
    }
}
