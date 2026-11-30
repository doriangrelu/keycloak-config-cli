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

import io.github.doriangrelu.keycloak.config.domain.definition.ClientFlows;
import io.github.doriangrelu.keycloak.config.domain.definition.ElementType;
import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.StandardLayout;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.ElementKeys;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyValue;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The keys of the elements as the rules see them (ADR-009): nested objects flattened into key paths, lists of scalars
 * as {@link KeyValue.Listed}, lists of objects as {@link KeyValue.Shapeless}. Keys are relative to the object of the
 * element. Also writes the keys the rules add to an element.
 */
final class KeyViews {

    private static final List<String> FLOW_KEYS = List.of(
            "publicClient",
            "standardFlowEnabled",
            "implicitFlowEnabled",
            "directAccessGrantsEnabled",
            "serviceAccountsEnabled");

    private KeyViews() {}

    /**
     * A key of the flattened view of an object, before it becomes a value of the rules ({@link KeyValue}) or a value
     * to compare: the one flattening of ADR-009, for both.
     */
    sealed interface Flat {

        /** A scalar, as written. */
        record Text(String value) implements Flat {}

        /** A list of scalars, as written. */
        record Texts(List<String> values) implements Flat {}

        /** An object: present, and flattened into the keys of its leaves. */
        record Node() implements Flat {}

        /** A list of objects, kept whole. */
        record Whole(TreeObject holder, String key) implements Flat {

            /** The list as plain Java values: maps, lists, text, numbers, booleans and null. */
            Object plain() {
                return this.holder.entry(this.key).map(TreeObject.Entry::plain).orElse(null);
            }
        }
    }

    /** A client: its keys, the five flows always present with their effective value. */
    static ElementKeys client(final TreeObject client) {
        return new ElementKeys(keyValues(clientView(client)));
    }

    /** A role: its keys, and {@code client}, the identifier of its client, for a client role. */
    static ElementKeys role(final TreeObject role, final Optional<String> clientId) {
        return new ElementKeys(keyValues(roleView(role, clientId)));
    }

    /** A group: its keys without the sub-groups, and its {@code path}. */
    static ElementKeys group(final TreeObject group, final String path) {
        return new ElementKeys(keyValues(groupView(group, path)));
    }

    /** The top-level keys of a realm file, without the elements and the other lists of objects. */
    static Map<KeyPath, KeyValue> realm(final TreeObject document) {
        Set<String> skipped =
                new HashSet<>(Set.of(ElementType.CLIENT.key(), ElementType.ROLE.key(), ElementType.GROUP.key()));
        for (String key : document.keys()) {
            if (document.shape(key) == TreeObject.Shape.OBJECTS) {
                skipped.add(key);
            }
        }
        return keyValues(flatten(document, skipped));
    }

    /**
     * The keys written in a client, without the default value of the flows not written: what {@code diff} compares.
     * A flow not written says nothing about the client in Keycloak, which may have been created another way: it is not
     * compared.
     */
    static Map<KeyPath, Flat> writtenClientView(final TreeObject client) {
        return flatten(client, Set.of());
    }

    /** The flattened view of {@link #client}. */
    static Map<KeyPath, Flat> clientView(final TreeObject client) {
        Map<KeyPath, Flat> keys = flatten(client, Set.of());
        ClientFlows defaults = ClientFlows.KEYCLOAK_DEFAULTS;
        List<Boolean> effective = List.of(
                defaults.publicClient(),
                defaults.standardFlow(),
                defaults.implicitFlow(),
                defaults.directAccessGrants(),
                defaults.serviceAccounts());
        for (int i = 0; i < FLOW_KEYS.size(); i++) {
            keys.putIfAbsent(new KeyPath(List.of(FLOW_KEYS.get(i))), new Flat.Text(String.valueOf(effective.get(i))));
        }
        return keys;
    }

    /** The flattened view of {@link #role}. */
    static Map<KeyPath, Flat> roleView(final TreeObject role, final Optional<String> clientId) {
        Map<KeyPath, Flat> keys = flatten(role, Set.of());
        clientId.ifPresent(id -> keys.put(new KeyPath(List.of("client")), new Flat.Text(id)));
        return keys;
    }

    /**
     * The keys written in a role that {@code diff} compares: {@code clientRole} and {@code composite}, which Keycloak
     * derives from where the role is and from its composites, are left out.
     */
    static Map<KeyPath, Flat> writtenRoleView(final TreeObject role, final Optional<String> clientId) {
        Map<KeyPath, Flat> keys = roleView(role, clientId);
        keys.remove(new KeyPath(List.of("clientRole")));
        keys.remove(new KeyPath(List.of("composite")));
        return keys;
    }

    /** The flattened view of {@link #group}. */
    static Map<KeyPath, Flat> groupView(final TreeObject group, final String path) {
        Map<KeyPath, Flat> keys = flatten(group, Set.of("subGroups"));
        keys.put(new KeyPath(List.of("path")), new Flat.Text(path));
        return keys;
    }

    /**
     * The flattened view of the realm that {@code realm diff} compares: the top-level keys the standard layout puts in
     * the realm file, lists of objects included; neither the elements nor the keys of {@code 50-links}.
     */
    static Map<KeyPath, Flat> realmView(final TreeObject document) {
        String realmFile = StandardLayout.stems().getFirst();
        Set<String> skipped = new HashSet<>();
        for (String key : document.keys()) {
            if (!StandardLayout.fileStemOf(key).equals(realmFile)) {
                skipped.add(key);
            }
        }
        return flatten(document, skipped);
    }

    /** The values of the rules: an object and a list of objects have no shape. */
    private static Map<KeyPath, KeyValue> keyValues(final Map<KeyPath, Flat> flat) {
        Map<KeyPath, KeyValue> keys = new LinkedHashMap<>();
        flat.forEach((path, value) -> keys.put(
                path,
                switch (value) {
                    case Flat.Text text -> new KeyValue.Scalar(TemplatedValue.of(text.value()));
                    case Flat.Texts texts ->
                        new KeyValue.Listed(
                                texts.values().stream().map(TemplatedValue::of).toList());
                    case Flat.Node ignored -> new KeyValue.Shapeless();
                    case Flat.Whole ignored -> new KeyValue.Shapeless();
                }));
        return keys;
    }

    /** The view of each element of a file, at the position the file is read at. */
    static Map<Origin, ElementKeys> elements(final String file, final TreeObject document) {
        Map<Origin, ElementKeys> elements = new LinkedHashMap<>();
        for (TreeObject client : document.objects(ElementType.CLIENT.key())) {
            elements.put(origin(file, client), client(client));
        }
        document.object(ElementType.ROLE.key()).ifPresent(roles -> {
            for (TreeObject role : roles.objects("realm")) {
                elements.put(origin(file, role), role(role, Optional.empty()));
            }
            roles.object("client")
                    .ifPresent(clients -> clients.objectLists().forEach((clientId, list) -> {
                        for (TreeObject role : list) {
                            elements.put(origin(file, role), role(role, Optional.of(clientId)));
                        }
                    }));
        });
        groups(file, document.objects(ElementType.GROUP.key()), "", elements);
        return elements;
    }

    /**
     * Writes the keys added by the rules, after the keys of the element: a key already written is never overwritten,
     * and the parents of a nested key are created. A key whose parent is not an object is left out.
     */
    static void write(final TreeObject element, final ElementKeys added) {
        added.values().forEach((path, value) -> {
            if (value instanceof KeyValue.Shapeless) {
                return;
            }
            TreeObject holder = element;
            List<String> segments = path.segments();
            for (String parent : segments.subList(0, segments.size() - 1)) {
                TreeObject.Shape shape = holder.shape(parent);
                if (shape == TreeObject.Shape.NONE) {
                    holder = holder.objectOrCreate(parent);
                } else if (shape == TreeObject.Shape.OBJECT) {
                    holder = holder.object(parent).orElseThrow();
                } else {
                    return;
                }
            }
            String last = segments.getLast();
            if (holder.shape(last) != TreeObject.Shape.NONE) {
                return;
            }
            switch (value) {
                case KeyValue.Scalar scalar ->
                    holder.setScalar(last, scalar.value().raw());
                case KeyValue.Listed listed -> holder.setTexts(last, listed.values());
                case KeyValue.Shapeless ignored -> {}
            }
        });
    }

    private static void groups(
            final String file,
            final List<TreeObject> groups,
            final String parentPath,
            final Map<Origin, ElementKeys> elements) {
        for (TreeObject group : groups) {
            String path = parentPath + "/" + group.text("name").orElse("");
            elements.put(origin(file, group), group(group, path));
            groups(file, group.objects("subGroups"), path, elements);
        }
    }

    private static Origin origin(final String file, final TreeObject object) {
        return new Origin(file, object.line(), object.column());
    }

    private static Map<KeyPath, Flat> flatten(final TreeObject object, final Set<String> skipped) {
        Map<KeyPath, Flat> keys = new LinkedHashMap<>();
        for (String key : object.keys()) {
            if (!skipped.contains(key)) {
                flattenKey(object, key, List.of(), keys);
            }
        }
        return keys;
    }

    private static void flattenKey(
            final TreeObject object, final String key, final List<String> prefix, final Map<KeyPath, Flat> keys) {
        List<String> segments = new ArrayList<>(prefix);
        segments.add(key);
        switch (object.shape(key)) {
            case NONE -> {}
            case SCALAR ->
                keys.put(new KeyPath(segments), new Flat.Text(object.text(key).orElse("")));
            case SCALARS -> keys.put(new KeyPath(segments), new Flat.Texts(List.copyOf(object.texts(key))));
            case OBJECTS -> keys.put(new KeyPath(segments), new Flat.Whole(object, key));
            case OBJECT -> {
                TreeObject child = object.object(key).orElseThrow();
                // The object itself is a key too (present, but with no value to compare), beside its leaves
                keys.put(new KeyPath(segments), new Flat.Node());
                for (String name : child.keys()) {
                    flattenKey(child, name, segments, keys);
                }
            }
        }
    }
}
