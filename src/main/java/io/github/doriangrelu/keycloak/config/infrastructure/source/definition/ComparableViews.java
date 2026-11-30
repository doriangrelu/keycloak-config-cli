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
import io.github.doriangrelu.keycloak.config.domain.definition.InvalidTemplatedValueException;
import io.github.doriangrelu.keycloak.config.domain.definition.SecretKeyNames;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ComparableValue;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ElementRef;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * The view of an element that {@code diff} compares, in the files or in a document of Keycloak: the keys of
 * {@link KeyViews} (one flattening), each with a value to compare. The shape of a value follows its key: the lists
 * Keycloak keeps as sets are unordered lists, the other lists of scalars are ordered, the lists of objects are blocks
 * in a canonical form (keys sorted, objects sorted by their name, alias or client id). An object is not a key of its
 * own: its leaves are.
 */
final class ComparableViews {

    /**
     * The lists of scalars Keycloak keeps as sets, compared without order, by key path relative to the element; a
     * {@code *} segment stands for any key (a client id). Every other list of scalars is compared in order.
     */
    static final List<KeyPath> UNORDERED_KEYS = Stream.of(
                    "redirectUris",
                    "webOrigins",
                    "defaultClientScopes",
                    "optionalClientScopes",
                    "realmRoles",
                    "clientRoles.*",
                    "composites.realm",
                    "composites.client.*",
                    "defaultDefaultClientScopes",
                    "defaultOptionalClientScopes",
                    "eventsListeners",
                    "enabledEventTypes",
                    "supportedLocales")
            .map(KeyPath::parse)
            .toList();

    /**
     * The names of keys holding a secret that {@link SecretKeyNames} does not tell: the bind credential of a
     * component.
     */
    private static final Set<String> OTHER_SECRET_KEYS = Set.of("bindCredential");

    /** The value Keycloak gives a secret it hides. */
    private static final String MASK = "**********";

    /** What a block holds in place of a secret: never the value, never the name of its variable. */
    private static final String HIDDEN = "(secret)";

    /** The protocol of an object that writes none. */
    private static final String DEFAULT_PROTOCOL = "openid-connect";

    /** The keys that identify an object of a list, in the order they are looked for. */
    private static final List<String> IDENTIFIERS = List.of("name", "alias", "clientId");

    private ComparableViews() {}

    /**
     * How the values of one side are read: the files render their placeholders, a document of Keycloak hides them.
     */
    sealed interface Side {

        /** The files: placeholders rendered with the values, then their default value. */
        record Files(Map<String, String> values) implements Side {
            public Files {
                values = Map.copyOf(values);
            }
        }

        /** A document of Keycloak in the import format: a placeholder stands for a secret. */
        record Document() implements Side {}
    }

    /** The element in a document: empty when the document does not hold it. */
    static Optional<Map<KeyPath, KeyViews.Flat>> find(
            final TreeObject document, final ElementRef ref, final Side side) {
        return switch (ref.kind()) {
            case REALM -> Optional.of(KeyViews.realmView(document));
            case CLIENT ->
                document.objects(ElementType.CLIENT.key()).stream()
                        .filter(client -> client.text("clientId")
                                .filter(id -> is(id, ref.id(), side))
                                .isPresent())
                        .findFirst()
                        .map(KeyViews::writtenClientView);
            case REALM_ROLE ->
                document.object(ElementType.ROLE.key()).stream()
                        .flatMap(roles -> roles.objects("realm").stream())
                        .filter(role -> named(role, ref.id(), side))
                        .findFirst()
                        .map(role -> KeyViews.writtenRoleView(role, Optional.empty()));
            case CLIENT_ROLE -> clientRole(document, ref, side);
            case GROUP -> group(document.objects(ElementType.GROUP.key()), "", "", ref.id(), side);
        };
    }

    /** The values to compare of a flattened view. */
    static Map<KeyPath, ComparableValue> values(final Map<KeyPath, KeyViews.Flat> flat, final Side side) {
        Map<KeyPath, ComparableValue> values = new LinkedHashMap<>();
        flat.forEach((key, value) -> {
            switch (value) {
                case KeyViews.Flat.Node ignored -> {}
                case KeyViews.Flat.Text text -> values.put(key, scalar(key, text.value(), side));
                case KeyViews.Flat.Texts texts -> values.put(key, list(key, texts.values(), side));
                case KeyViews.Flat.Whole whole -> values.put(key, block(whole.key(), whole.plain(), side));
            }
        });
        return values;
    }

    private static Optional<Map<KeyPath, KeyViews.Flat>> clientRole(
            final TreeObject document, final ElementRef ref, final Side side) {
        String clientId = ref.clientId().orElseThrow();
        return document.object(ElementType.ROLE.key()).flatMap(roles -> roles.object("client")).stream()
                .flatMap(clients -> clients.objectLists().entrySet().stream())
                .filter(entry -> is(entry.getKey(), clientId, side))
                .flatMap(entry -> entry.getValue().stream()
                        .filter(role -> named(role, ref.id(), side))
                        .map(role -> KeyViews.writtenRoleView(role, Optional.of(entry.getKey()))))
                .findFirst();
    }

    private static Optional<Map<KeyPath, KeyViews.Flat>> group(
            final List<TreeObject> groups,
            final String parentPath,
            final String parentRendered,
            final String path,
            final Side side) {
        for (TreeObject group : groups) {
            String name = group.text("name").orElse("");
            String written = parentPath + "/" + name;
            String rendered = parentRendered + "/" + rendered(name, side);
            if (written.equals(path) || rendered.equals(path)) {
                return Optional.of(KeyViews.groupView(group, written));
            }
            Optional<Map<KeyPath, KeyViews.Flat>> found =
                    group(group.objects("subGroups"), written, rendered, path, side);
            if (found.isPresent()) {
                return found;
            }
        }
        return Optional.empty();
    }

    private static boolean named(final TreeObject object, final String name, final Side side) {
        return object.text("name").filter(written -> is(written, name, side)).isPresent();
    }

    /** Whether an identifier as written is the one looked for, as written or rendered. */
    private static boolean is(final String written, final String wanted, final Side side) {
        return written.equals(wanted) || rendered(written, side).equals(wanted);
    }

    private static String rendered(final String written, final Side side) {
        if (side instanceof Side.Files files) {
            try {
                return TemplatedValue.of(written).rendered(files.values());
            } catch (InvalidTemplatedValueException e) {
                return written;
            }
        }
        return written;
    }

    private static ComparableValue scalar(final KeyPath key, final String text, final Side side) {
        if (isUnordered(key)) {
            return list(key, List.of(text), side);
        }
        if (isSecret(key)) {
            return new ComparableValue.Secret();
        }
        return switch (side) {
            case Side.Document ignored ->
                hidden(text) ? new ComparableValue.Secret() : new ComparableValue.Scalar(text);
            case Side.Files files -> {
                Optional<String> missing = missing(text, files);
                yield missing.<ComparableValue>map(ComparableValue.Unresolved::new)
                        .orElseGet(() -> new ComparableValue.Scalar(
                                TemplatedValue.of(text).rendered(files.values())));
            }
        };
    }

    private static ComparableValue list(final KeyPath key, final List<String> texts, final Side side) {
        if (isSecret(key)) {
            return new ComparableValue.Secret();
        }
        boolean ordered = !isUnordered(key);
        return switch (side) {
            case Side.Document ignored ->
                texts.stream().anyMatch(ComparableViews::hidden)
                        ? new ComparableValue.Secret()
                        : new ComparableValue.Values(texts, ordered);
            case Side.Files files -> {
                Optional<String> missing = texts.stream()
                        .map(text -> missing(text, files))
                        .flatMap(Optional::stream)
                        .findFirst();
                yield missing.<ComparableValue>map(ComparableValue.Unresolved::new)
                        .orElseGet(() -> new ComparableValue.Values(
                                texts.stream()
                                        .map(text -> TemplatedValue.of(text).rendered(files.values()))
                                        .toList(),
                                ordered));
            }
        };
    }

    /** A list of objects, written in its canonical form; a placeholder of the files without value leaves it out. */
    private static ComparableValue block(final String key, final Object plain, final Side side) {
        List<String> missing = new ArrayList<>();
        String canonical = canonical(key, plain, side, missing);
        if (!missing.isEmpty()) {
            return new ComparableValue.Unresolved(missing.getFirst());
        }
        if (plain instanceof Map<?, ?>) {
            return ComparableValue.Block.object(canonical, leaves(key, plain, side));
        }
        return items(key, plain, side)
                .map(ComparableValue.Block::of)
                .orElseGet(() -> new ComparableValue.Block(canonical));
    }

    /**
     * The leaves of a value, by their path: what a comparison takes leaf by leaf, so that a leaf only one side writes
     * can be left out. A list of scalars is one leaf; a list of objects gives its size ({@code <path>.#}) and the
     * leaves of each object, under its identifier when each has a distinct one, else under its place.
     */
    private static Map<String, String> leaves(final String key, final Object value, final Side side) {
        Map<String, String> leaves = new TreeMap<>();
        leaves(key, value, side, "", leaves);
        return leaves;
    }

    private static void leaves(
            final String key,
            final Object value,
            final Side side,
            final String path,
            final Map<String, String> leaves) {
        if (value instanceof Map<?, ?> map) {
            map.forEach((name, entry) -> {
                if (entry != null) {
                    leaves(String.valueOf(name), entry, side, path + "." + quoted(String.valueOf(name)), leaves);
                }
            });
            return;
        }
        if (value instanceof List<?> list && list.stream().anyMatch(item -> item instanceof Map<?, ?>)) {
            leaves.put(path + ".#", String.valueOf(list.size()));
            List<Optional<String>> identifiers =
                    list.stream().map(item -> identifier(item, side)).toList();
            boolean named = identifiers.stream().allMatch(Optional::isPresent)
                    && identifiers.stream().distinct().count() == identifiers.size();
            List<Object> ordered = new ArrayList<>(list);
            if (!named && identifiers.stream().allMatch(Optional::isPresent)) {
                // as the canonical form orders them
                ordered.sort(Comparator.comparing(
                                (Object item) -> identifier(item, side).orElseThrow())
                        .thenComparing(item -> canonical(key, item, side, new ArrayList<>())));
            }
            for (int i = 0; i < ordered.size(); i++) {
                Object item = ordered.get(i);
                String place = named ? identifier(item, side).orElseThrow() : String.valueOf(i);
                leaves(key, item, side, path + "[" + quoted(place) + "]", leaves);
            }
            return;
        }
        leaves.put(path, canonical(key, value, side, new ArrayList<>()));
    }

    /**
     * The objects of a list each named, in the order of the canonical form, which the comparison takes one by one;
     * empty for an object, or for a list with an object without name or two objects of the same name.
     */
    private static Optional<List<ComparableValue.Block.Item>> items(
            final String key, final Object plain, final Side side) {
        if (!(plain instanceof List<?> list)) {
            return Optional.empty();
        }
        List<ComparableValue.Block.Item> items = new ArrayList<>();
        for (Object item : list) {
            Optional<String> identifier = identifier(item, side);
            if (identifier.isEmpty()) {
                return Optional.empty();
            }
            items.add(new ComparableValue.Block.Item(
                    identifier.get(), canonical(key, item, side, new ArrayList<>()), leaves(key, item, side)));
        }
        if (items.stream()
                        .map(ComparableValue.Block.Item::identifier)
                        .distinct()
                        .count()
                != items.size()) {
            return Optional.empty();
        }
        items.sort(Comparator.comparing(ComparableValue.Block.Item::identifier)
                .thenComparing(ComparableValue.Block.Item::canonical));
        return Optional.of(items);
    }

    /**
     * The canonical form of a value: the keys of an object sorted, its null entries left out; the objects of a list
     * sorted by their identifier when each has one (the protocol first, then the name, alias or client id), else kept
     * in order. A secret is replaced: its key tells a secret (on both sides), or it is a placeholder in a document of
     * Keycloak. The placeholders of the files are rendered.
     */
    private static String canonical(final String key, final Object value, final Side side, final List<String> missing) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> sorted = new TreeMap<>();
            map.forEach((name, entry) -> {
                if (entry != null) {
                    sorted.put(String.valueOf(name), entry);
                }
            });
            List<String> entries = new ArrayList<>();
            sorted.forEach((name, entry) -> entries.add(quoted(name) + ":" + canonical(name, entry, side, missing)));
            return "{" + String.join(",", entries) + "}";
        }
        if (value instanceof List<?> list) {
            List<Item> items = new ArrayList<>();
            for (Object item : list) {
                items.add(new Item(identifier(item, side), canonical(key, item, side, missing)));
            }
            if (items.stream().allMatch(item -> item.identifier().isPresent())) {
                items.sort(Comparator.comparing((Item item) -> item.identifier().orElseThrow())
                        .thenComparing(Item::canonical));
            }
            return "[" + String.join(",", items.stream().map(Item::canonical).toList()) + "]";
        }
        if (value == null) {
            return "null";
        }
        return leaf(key, String.valueOf(value), side, missing);
    }

    private record Item(Optional<String> identifier, String canonical) {}

    /**
     * The identifier of an object of a list: its protocol, then its name, alias or client id; on the files side, as
     * rendered with the values, then the default values (a placeholder without either leaves the whole list out of
     * the comparison, through its leaves).
     */
    private static Optional<String> identifier(final Object item, final Side side) {
        if (!(item instanceof Map<?, ?> map)) {
            return Optional.empty();
        }
        // Keycloak gives an object without protocol the protocol of OpenID Connect
        String protocol =
                map.get("protocol") == null ? DEFAULT_PROTOCOL : rendered(String.valueOf(map.get("protocol")), side);
        return IDENTIFIERS.stream()
                .map(map::get)
                .filter(Objects::nonNull)
                .findFirst()
                .map(identifier -> protocol + "\u0000" + rendered(String.valueOf(identifier), side));
    }

    /**
     * A scalar of a block. A key holding a secret is hidden on both sides, whatever it holds; a placeholder of a
     * document of Keycloak stands for a value Keycloak hides; a placeholder of the files is rendered, and one without
     * value leaves the block out of the comparison.
     */
    private static String leaf(final String key, final String text, final Side side, final List<String> missing) {
        if (isSecretKey(key)) {
            return HIDDEN;
        }
        return switch (side) {
            case Side.Document ignored -> hidden(text) ? HIDDEN : quoted(text);
            case Side.Files files -> {
                missing(text, files).ifPresent(missing::add);
                yield quoted(TemplatedValue.of(text).rendered(files.values()));
            }
        };
    }

    private static String quoted(final String text) {
        return "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    /** The first variable of a value of the files that has neither a value nor a default value. */
    private static Optional<String> missing(final String text, final Side.Files files) {
        return TemplatedValue.of(text).variables().stream()
                .filter(variable -> !files.values().containsKey(variable.name())
                        && variable.defaultValue().isEmpty())
                .map(TemplatedValue.Variable::name)
                .findFirst();
    }

    /** A value of a document of Keycloak that stands for a secret. */
    private static boolean hidden(final String text) {
        return text.contains("{{") || MASK.equals(text);
    }

    private static boolean isSecret(final KeyPath key) {
        return isSecretKey(key.segments().getLast());
    }

    private static boolean isSecretKey(final String name) {
        return SecretKeyNames.isSecretKey(name) || OTHER_SECRET_KEYS.contains(name);
    }

    /** Whether a key is one of {@link #UNORDERED_KEYS}. */
    private static boolean isUnordered(final KeyPath key) {
        List<String> segments = key.segments();
        return UNORDERED_KEYS.stream()
                .map(KeyPath::segments)
                .anyMatch(pattern -> pattern.size() == segments.size()
                        && IntStream.range(0, segments.size())
                                .allMatch(i -> pattern.get(i).equals("*")
                                        || pattern.get(i).equals(segments.get(i))));
    }
}
