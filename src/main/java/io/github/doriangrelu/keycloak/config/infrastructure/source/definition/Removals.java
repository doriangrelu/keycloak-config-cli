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

import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Removal;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import java.util.List;
import java.util.Optional;

/**
 * Applies the removals of a file to its tree (ADR-015): an object leaves its list, a key leaves its object, a value
 * leaves its list. A list stays, even empty, except the list of a client under {@code clientRoles} or
 * {@code composites.client}, removed with its key once empty. What is no longer in the tree is skipped.
 */
final class Removals {

    private static final List<String> CLIENT_ROLES = List.of("clientRoles");
    private static final List<String> CLIENT_COMPOSITES = List.of("composites", "client");

    private Removals() {}

    /** The file a removal writes. */
    static String fileOf(final Removal removal) {
        return switch (removal) {
            case Removal.Entry entry -> entry.object().file();
            case Removal.Key key -> key.file();
            case Removal.Value value -> value.file();
        };
    }

    /**
     * Applies, in order, the removals of {@code file}; the others are ignored.
     *
     * @param root the root of the tree of the file
     */
    static void apply(final TreeObject root, final String file, final List<Removal> removals) {
        for (Removal removal : removals) {
            if (!fileOf(removal).equals(file)) {
                continue;
            }
            switch (removal) {
                case Removal.Entry entry -> removeObject(root, entry.object());
                case Removal.Key key ->
                    holder(root, key.holder())
                            .flatMap(holder -> parent(holder, key.key()))
                            .ifPresent(parent -> parent.remove(last(key.key())));
                case Removal.Value value ->
                    holder(root, value.holder()).ifPresent(holder -> removeValue(holder, value.key(), value.value()));
            }
        }
    }

    /** Removes the object written at a position from the list holding it, anywhere under {@code object}. */
    private static boolean removeObject(final TreeObject object, final Origin at) {
        for (String key : object.keys()) {
            switch (object.shape(key)) {
                case OBJECTS -> {
                    if (object.removeObject(key, at)) {
                        return true;
                    }
                    for (TreeObject child : object.objects(key)) {
                        if (removeObject(child, at)) {
                            return true;
                        }
                    }
                }
                case OBJECT -> {
                    if (object.object(key)
                            .filter(child -> removeObject(child, at))
                            .isPresent()) {
                        return true;
                    }
                }
                default -> {}
            }
        }
        return false;
    }

    /** The root for an empty holder, else the object written at its position, anywhere in the tree. */
    private static Optional<TreeObject> holder(final TreeObject root, final Optional<Origin> holder) {
        return holder.isEmpty() ? Optional.of(root) : find(root, holder.get());
    }

    /** The object written at a position, anywhere under {@code object}. */
    static Optional<TreeObject> find(final TreeObject object, final Origin at) {
        for (String key : object.keys()) {
            List<TreeObject> children = switch (object.shape(key)) {
                case OBJECT -> object.object(key).stream().toList();
                case OBJECTS -> object.objects(key);
                default -> List.of();
            };
            for (TreeObject child : children) {
                if (child.isAt(at)) {
                    return Optional.of(child);
                }
                Optional<TreeObject> found = find(child, at);
                if (found.isPresent()) {
                    return found;
                }
            }
        }
        return Optional.empty();
    }

    /** The object holding the last segment of a key. */
    private static Optional<TreeObject> parent(final TreeObject holder, final KeyPath key) {
        List<String> segments = key.segments();
        Optional<TreeObject> current = Optional.of(holder);
        for (String segment : segments.subList(0, segments.size() - 1)) {
            current = current.flatMap(object -> object.object(segment));
        }
        return current;
    }

    private static String last(final KeyPath key) {
        return key.segments().getLast();
    }

    /** Removes every occurrence of a value; the list of a client of roles or composites goes once empty. */
    private static void removeValue(final TreeObject holder, final KeyPath key, final String value) {
        Optional<TreeObject> parent = parent(holder, key);
        if (parent.isEmpty()) {
            return;
        }
        String name = last(key);
        List<String> values = parent.get().texts(name);
        if (!values.contains(value)) {
            return;
        }
        List<TemplatedValue> kept = values.stream()
                .filter(written -> !written.equals(value))
                .map(TemplatedValue::new)
                .toList();
        if (kept.isEmpty() && isClientList(key)) {
            parent.get().remove(name);
        } else {
            parent.get().setTexts(name, kept);
        }
    }

    private static boolean isClientList(final KeyPath key) {
        List<String> segments = key.segments();
        List<String> prefix = segments.subList(0, segments.size() - 1);
        return prefix.equals(CLIENT_ROLES) || prefix.equals(CLIENT_COMPOSITES);
    }
}
