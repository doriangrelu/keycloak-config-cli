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

package io.github.doriangrelu.keycloak.config.domain.definition.citation;

import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ElementRef;
import java.util.List;
import java.util.Optional;

/**
 * Every citation of the elements of a realm in its files, and the free texts that may name them.
 *
 * @param citations the references
 * @param mentions the free texts
 */
public record Citations(List<Citation> citations, List<Mention> mentions) {

    public Citations {
        citations = List.copyOf(citations);
        mentions = List.copyOf(mentions);
    }

    public static Citations none() {
        return new Citations(List.of(), List.of());
    }

    /** The citations of this element: same kind, identifiers equal to the text written. */
    public List<Citation> of(final ElementRef element) {
        return this.citations.stream()
                .filter(citation -> sameKind(citation, element) && sameIds(citation.cited(), element))
                .toList();
    }

    /** The other citations that may cite this element, a placeholder standing for any text. */
    public List<Citation> possibly(final ElementRef element) {
        return this.citations.stream()
                .filter(citation -> sameKind(citation, element)
                        && !sameIds(citation.cited(), element)
                        && mayEqual(citation.cited(), element))
                .toList();
    }

    /** The free texts equal to the identifier of the element, or holding it between double quotes. */
    public List<Mention> mentioning(final ElementRef element) {
        String identifier = element.clientId()
                .map(clientId -> clientId + "/" + element.id())
                .orElse(element.id());
        String quoted = "\"" + identifier + "\"";
        return this.mentions.stream()
                .filter(mention ->
                        mention.text().equals(identifier) || mention.text().contains(quoted))
                .toList();
    }

    private static boolean sameKind(final Citation citation, final ElementRef element) {
        return citation.cited().kind() == element.kind();
    }

    private static boolean sameIds(final ElementRef left, final ElementRef right) {
        return left.id().equals(right.id()) && left.clientId().equals(right.clientId());
    }

    private static boolean mayEqual(final ElementRef left, final ElementRef right) {
        return new TemplatedValue(left.id()).mayEqual(new TemplatedValue(right.id()))
                && mayEqual(left.clientId(), right.clientId());
    }

    private static boolean mayEqual(final Optional<String> left, final Optional<String> right) {
        if (left.isPresent() != right.isPresent()) {
            return false;
        }
        return left.isEmpty() || new TemplatedValue(left.get()).mayEqual(new TemplatedValue(right.get()));
    }
}
