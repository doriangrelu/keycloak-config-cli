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

import io.github.doriangrelu.keycloak.config.domain.definition.ElementType;
import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citation;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citations;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citing;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.CitingKind;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Mention;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Removal;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ElementRef;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * The citations of the elements of a realm written in a file, before rendering (ADR-015): the roles, groups and
 * clients named by the groups, the composites of the roles, the users, the scope mappings, the default groups and the
 * mappers of the identity providers, and the free texts of the {@code authorizationSettings} of the clients. Keys are
 * relative to the object that cites.
 */
final class CitationKeys {

    private static final String CLIENT_SCOPE_MAPPINGS = "clientScopeMappings";

    private final String file;
    private final Set<String> clientIds;
    private final List<Citation> citations = new ArrayList<>();
    private final List<Mention> mentions = new ArrayList<>();

    private CitationKeys(final String file, final Set<String> clientIds) {
        this.file = file;
        this.clientIds = clientIds;
    }

    /** The identifiers of the clients a file declares, in {@code clients} or {@code roles.client}. */
    static Set<String> clientIds(final TreeObject document) {
        Set<String> ids = new LinkedHashSet<>();
        for (TreeObject client : document.objects(ElementType.CLIENT.key())) {
            client.text("clientId").ifPresent(ids::add);
        }
        document.object(ElementType.ROLE.key())
                .flatMap(roles -> roles.object("client"))
                .ifPresent(clients -> ids.addAll(clients.objectLists().keySet()));
        return ids;
    }

    /**
     * The citations of a file, in the order of its keys.
     *
     * @param file the name of the file in the folder of the realm
     * @param clientIds the clients of the folder: a role {@code <clientId>.<role>} of a mapper is a role of one of them
     */
    static Citations read(final String file, final TreeObject document, final Set<String> clientIds) {
        CitationKeys reader = new CitationKeys(file, Set.copyOf(clientIds));
        for (String key : document.keys()) {
            switch (key) {
                case "defaultGroups" -> reader.defaultGroups(document);
                case "clients" -> document.objects(key).forEach(reader::client);
                case "roles" -> document.object(key).ifPresent(reader::roles);
                case "groups" -> reader.groups(document.objects(key), "");
                case "users" -> document.objects(key).forEach(reader::user);
                case "scopeMappings" -> document.objects(key).forEach(reader::scopeMapping);
                case CLIENT_SCOPE_MAPPINGS -> document.object(key).ifPresent(reader::clientScopeMappings);
                case "identityProviderMappers" -> document.objects(key).forEach(reader::mapper);
                default -> {}
            }
        }
        return new Citations(reader.citations, reader.mentions);
    }

    private void defaultGroups(final TreeObject document) {
        Citing citing = new Citing(CitingKind.DEFAULT_GROUPS, "defaultGroups", new Origin(this.file, 0));
        KeyPath key = path("defaultGroups");
        for (String group : document.texts("defaultGroups")) {
            this.citations.add(new Citation(
                    ElementRef.group(group),
                    citing,
                    key,
                    group,
                    Optional.of(new Removal.Value(this.file, Optional.empty(), key, group))));
        }
    }

    private void client(final TreeObject client) {
        Citing citing = citing(CitingKind.CLIENT, client.text("clientId").orElse(""), client);
        client.object("authorizationSettings")
                .ifPresent(settings -> mentions(citing, settings, List.of("authorizationSettings")));
    }

    private void mentions(final Citing citing, final TreeObject object, final List<String> prefix) {
        for (String key : object.keys()) {
            List<String> segments = new ArrayList<>(prefix);
            segments.add(key);
            KeyPath path = new KeyPath(segments);
            switch (object.shape(key)) {
                case NONE -> {}
                case SCALAR -> object.text(key).ifPresent(text -> this.mentions.add(new Mention(citing, path, text)));
                case SCALARS -> object.texts(key).forEach(text -> this.mentions.add(new Mention(citing, path, text)));
                case OBJECT -> object.object(key).ifPresent(child -> mentions(citing, child, segments));
                case OBJECTS -> object.objects(key).forEach(child -> mentions(citing, child, segments));
            }
        }
    }

    private void roles(final TreeObject roles) {
        for (TreeObject role : roles.objects("realm")) {
            composites(citing(CitingKind.ROLE, role.text("name").orElse(""), role), role);
        }
        roles.object("client")
                .ifPresent(clients -> clients.objectLists().forEach((clientId, list) -> {
                    if (list.isEmpty()) {
                        emptyList(
                                new Citing(CitingKind.ROLE, clientId, new Origin(this.file, 0)),
                                Optional.empty(),
                                path("roles", "client", clientId),
                                clientId);
                    }
                    for (TreeObject role : list) {
                        composites(
                                citing(
                                        CitingKind.ROLE,
                                        clientId + "/" + role.text("name").orElse(""),
                                        role),
                                role);
                    }
                }));
    }

    private void composites(final Citing citing, final TreeObject role) {
        role.object("composites").ifPresent(composites -> {
            values(citing, role, path("composites", "realm"), composites.texts("realm"), ElementRef::realmRole);
            composites
                    .textLists("client")
                    .forEach((clientId, names) ->
                            clientList(citing, role, path("composites", "client", clientId), clientId, names));
        });
    }

    private void groups(final List<TreeObject> groups, final String parentPath) {
        for (TreeObject group : groups) {
            String groupPath = parentPath + "/" + group.text("name").orElse("");
            Citing citing = citing(CitingKind.GROUP, groupPath, group);
            values(citing, group, path("realmRoles"), group.texts("realmRoles"), ElementRef::realmRole);
            clientRoles(citing, group);
            groups(group.objects("subGroups"), groupPath);
        }
    }

    private void user(final TreeObject user) {
        Citing citing = citing(CitingKind.USER, user.text("username").orElse(""), user);
        values(citing, user, path("realmRoles"), user.texts("realmRoles"), ElementRef::realmRole);
        clientRoles(citing, user);
        values(citing, user, path("groups"), user.texts("groups"), ElementRef::group);
        user.text("serviceAccountClientId").ifPresent(clientId -> entry(citing, "serviceAccountClientId", clientId));
    }

    private void clientRoles(final Citing citing, final TreeObject holder) {
        holder.textLists("clientRoles")
                .forEach((clientId, names) ->
                        clientList(citing, holder, path("clientRoles", clientId), clientId, names));
    }

    /** The roles of a client under its key: each role, or the client itself when the list is empty. */
    private void clientList(
            final Citing citing,
            final TreeObject holder,
            final KeyPath key,
            final String clientId,
            final List<String> names) {
        if (names.isEmpty()) {
            emptyList(citing, Optional.of(origin(holder)), key, clientId);
        }
        values(citing, holder, key, names, name -> ElementRef.clientRole(clientId, name));
    }

    /**
     * An empty list under the key of a client ({@code roles.client}, {@code clientRoles}, {@code composites.client}):
     * no role cites the client, the key does; it goes with the client.
     */
    private void emptyList(
            final Citing citing, final Optional<Origin> holder, final KeyPath key, final String clientId) {
        this.citations.add(new Citation(
                ElementRef.client(clientId), citing, key, "[]", Optional.of(new Removal.Key(this.file, holder, key))));
    }

    /** An entry of {@code scopeMappings}: realm roles given to a client or a client scope. */
    private void scopeMapping(final TreeObject mapping) {
        Citing citing = citing(CitingKind.SCOPE_MAPPING, mappingName(mapping), mapping);
        values(citing, mapping, path("roles"), mapping.texts("roles"), ElementRef::realmRole);
        mapping.text("client").ifPresent(clientId -> entry(citing, "client", clientId));
    }

    /** {@code clientScopeMappings.<clientId>}: roles of that client given to a client or a client scope. */
    private void clientScopeMappings(final TreeObject mappings) {
        mappings.objectLists().forEach((clientId, list) -> {
            KeyPath key = path(CLIENT_SCOPE_MAPPINGS, clientId);
            this.citations.add(new Citation(
                    ElementRef.client(clientId),
                    new Citing(CitingKind.CLIENT_SCOPE_MAPPING, clientId, new Origin(this.file, 0)),
                    key,
                    clientId,
                    Optional.of(new Removal.Key(this.file, Optional.empty(), key))));
            for (TreeObject mapping : list) {
                Citing citing = citing(CitingKind.CLIENT_SCOPE_MAPPING, mappingName(mapping), mapping);
                values(
                        citing,
                        mapping,
                        path("roles"),
                        mapping.texts("roles"),
                        name -> ElementRef.clientRole(clientId, name));
                mapping.text("client").ifPresent(client -> entry(citing, "client", client));
            }
        });
    }

    /** A mapper of an identity provider: its role and group cannot be removed without changing what it does. */
    private void mapper(final TreeObject mapper) {
        Citing citing =
                citing(CitingKind.IDENTITY_PROVIDER_MAPPER, mapper.text("name").orElse(""), mapper);
        mapper.object("config").ifPresent(config -> {
            config.text("role")
                    .ifPresent(role -> this.citations.add(
                            new Citation(mapperRole(role), citing, path("config", "role"), role, Optional.empty())));
            config.text("group")
                    .ifPresent(group -> this.citations.add(new Citation(
                            ElementRef.group(group), citing, path("config", "group"), group, Optional.empty())));
        });
    }

    /** {@code <clientId>.<role>} when the text starts with a client of the folder (the longest), else a realm role. */
    private ElementRef mapperRole(final String role) {
        return this.clientIds.stream()
                .filter(clientId -> role.length() > clientId.length() + 1 && role.startsWith(clientId + "."))
                .max(Comparator.comparingInt(String::length))
                .map(clientId -> ElementRef.clientRole(clientId, role.substring(clientId.length() + 1)))
                .orElseGet(() -> ElementRef.realmRole(role));
    }

    /** Each value of a list of names, removed from the list. */
    private void values(
            final Citing citing,
            final TreeObject holder,
            final KeyPath key,
            final List<String> values,
            final Function<String, ElementRef> cited) {
        Optional<Origin> at = Optional.of(origin(holder));
        for (String value : values) {
            this.citations.add(new Citation(
                    cited.apply(value), citing, key, value, Optional.of(new Removal.Value(this.file, at, key, value))));
        }
    }

    /** A client named by an object that means nothing without it: the object is removed. */
    private void entry(final Citing citing, final String key, final String clientId) {
        this.citations.add(new Citation(
                ElementRef.client(clientId),
                citing,
                path(key),
                clientId,
                Optional.of(new Removal.Entry(citing.origin()))));
    }

    private static String mappingName(final TreeObject mapping) {
        return mapping.text("client").or(() -> mapping.text("clientScope")).orElse("");
    }

    private Citing citing(final CitingKind kind, final String name, final TreeObject object) {
        return new Citing(kind, name, origin(object));
    }

    private Origin origin(final TreeObject object) {
        return new Origin(this.file, object.line(), object.column());
    }

    private static KeyPath path(final String... segments) {
        return new KeyPath(List.of(segments));
    }
}
