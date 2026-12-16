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

import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citation;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Mention;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Removal;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ElementRef;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * What the deletion of a client, a role or a group removes from the files of its realm (ADR-015): the element and what
 * goes with it, then the citations removed with it; and what refuses the deletion.
 *
 * @param element the element deleted
 * @param deleted the element in each file, and what goes with it: the roles of a client, its service account, the
 *     sub-groups of a group
 * @param citations the citations removed, in the order of the index
 * @param manual the citations that cannot be removed, such as a mapper of an identity provider
 * @param uncertain the citations written with a placeholder that may name the element
 * @param mentions the free texts of {@code authorizationSettings} that may name the element
 * @param keptDeclaration when the element is the last of its type in the realm, the whole message telling that the
 *     type stays declared, its list left empty, such as {@code The groups stay declared (groups: []): ...}: printed
 *     as is
 */
public record DeletionPlan(
        ElementRef element,
        List<Deleted> deleted,
        List<Citation> citations,
        List<Citation> manual,
        List<Citation> uncertain,
        List<Mention> mentions,
        Optional<String> keptDeclaration) {

    /**
     * Something the deletion removes besides the citations.
     *
     * @param label what it is, such as {@code client shop} or {@code roles of shop (2): viewer, editor}
     * @param origin where it is written
     * @param removal what removes it; empty when it goes with another one, such as a sub-group
     */
    public record Deleted(String label, Origin origin, Optional<Removal> removal) {

        public Deleted {
            Objects.requireNonNull(label, "label");
            Objects.requireNonNull(origin, "origin");
            Objects.requireNonNull(removal, "removal");
        }
    }

    public DeletionPlan {
        Objects.requireNonNull(element, "element");
        deleted = List.copyOf(deleted);
        citations = List.copyOf(citations);
        manual = List.copyOf(manual);
        uncertain = List.copyOf(uncertain);
        mentions = List.copyOf(mentions);
        Objects.requireNonNull(keptDeclaration, "keptDeclaration");
    }

    /** Whether a citation must be handled by hand first: nothing is removed then. */
    public boolean refused() {
        return !this.manual.isEmpty() || !this.uncertain.isEmpty() || !this.mentions.isEmpty();
    }

    /** The removals of the deleted elements, then those of the citations, each once. */
    public List<Removal> removals() {
        Set<Removal> removals = new LinkedHashSet<>();
        Stream.concat(
                        this.deleted.stream().map(Deleted::removal),
                        this.citations.stream().map(Citation::removal))
                .flatMap(Optional::stream)
                .forEach(removals::add);
        return List.copyOf(removals);
    }

    /** The files the removals change, sorted by name. */
    public Set<String> files() {
        Set<String> files = new TreeSet<>();
        for (Removal removal : removals()) {
            files.add(
                    switch (removal) {
                        case Removal.Entry entry -> entry.object().file();
                        case Removal.Key key -> key.file();
                        case Removal.Value value -> value.file();
                    });
        }
        return Collections.unmodifiableSet(files);
    }
}
