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
import io.github.doriangrelu.keycloak.config.domain.definition.Defined;
import io.github.doriangrelu.keycloak.config.domain.definition.DeletionPlan;
import io.github.doriangrelu.keycloak.config.domain.definition.ElementDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.GroupDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.RealmDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.RoleDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citation;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citations;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.CitingKind;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Mention;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Removal;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ElementRef;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.BuiltIns;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * The deletion of a client, a role or a group from the files of its realm (ADR-015): a plan of everything removed with
 * it (its copies in every file, the roles and the service account of a client, the sub-groups of a group, each
 * citation that can be removed), refused when a citation cannot be removed safely. The realm itself is not deleted.
 */
public final class DeleteElement {

    private static final String DEFAULT_ROLES = "default-roles-";
    private static final String SERVICE_ACCOUNT_KEY = "serviceAccountClientId";
    private static final String CLIENT_SCOPE_MAPPINGS = "clientScopeMappings";
    private static final KeyPath MAPPING_ROLES = KeyPath.parse("roles");

    private final RealmDefinitions definitions;
    private final RuleBook rules;

    public DeleteElement(final RealmDefinitions definitions, final RuleBook rules) {
        this.definitions = Objects.requireNonNull(definitions, "definitions");
        this.rules = Objects.requireNonNull(rules, "rules");
    }

    /**
     * The plan of the deletion, nothing written.
     *
     * @param element the client, the role or the group, with its identifiers as written
     * @param warnings what the user must know about where the elements created by Keycloak come from
     * @throws UnknownRealmFolderException when the folder is not a realm of the shell
     * @throws UnknownClientException when no client has this id
     * @throws UnknownRoleException when no role of this owner has this name
     * @throws UnknownGroupException when no group has this path
     * @throws ReadOnlyRealmException when a file of the realm cannot be read before rendering
     * @throws BuiltInElementException when Keycloak creates the element
     * @throws DeletionRefusedException when a citation cannot be removed safely
     * @throws UnformattedFileException when a file the plan changes is not formatted yet
     */
    public DeletionPlan plan(final String folder, final ElementRef element, final Consumer<String> warnings) {
        RealmDefinition realm =
                this.definitions.load(folder).orElseThrow(() -> new UnknownRealmFolderException(folder));
        Cascade cascade = switch (element.kind()) {
            case CLIENT -> clientCascade(realm, element.id());
            case REALM_ROLE, CLIENT_ROLE -> roleCascade(realm, element);
            case GROUP -> groupCascade(realm, element.id());
            case REALM -> throw new IllegalArgumentException("The shell does not delete a realm");
        };
        if (realm.isReadOnly()) {
            throw new ReadOnlyRealmException(realm.unreadableFiles().getFirst());
        }
        if (builtIn(realm, element, this.rules.builtIns(warnings))) {
            throw new BuiltInElementException(element);
        }
        DeletionPlan plan = plan(element, cascade, this.definitions.citations(folder));
        if (plan.refused()) {
            throw new DeletionRefusedException(plan);
        }
        List<String> unformatted = this.definitions.unformattedFiles(folder);
        plan.files().stream().filter(unformatted::contains).findFirst().ifPresent(file -> {
            throw new UnformattedFileException(file);
        });
        return plan;
    }

    /**
     * Writes the plan.
     *
     * @return the files written, sorted by name
     * @throws DeletionRefusedException when the plan is refused
     * @throws RealmFilesChangedException when the files no longer give the same plan: a removal names its object by
     *     its position, which an edit made since the plan may give to another object
     */
    public List<String> apply(final String folder, final DeletionPlan plan) {
        if (plan.refused()) {
            throw new DeletionRefusedException(plan);
        }
        // the warnings were told with the plan
        DeletionPlan current = plan(folder, plan.element(), warning -> {});
        if (!current.removals().equals(plan.removals()) || !current.files().equals(plan.files())) {
            throw new RealmFilesChangedException(folder);
        }
        return this.definitions.remove(folder, plan.removals());
    }

    /**
     * What a deletion takes before its citations.
     *
     * @param deleted the copies of the element and what goes with them
     * @param removedObjects where the objects removed are written: their own citations go with them
     * @param cited the elements whose citations are removed
     * @param ignored the mentions written in an object removed
     */
    private record Cascade(
            List<DeletionPlan.Deleted> deleted,
            Set<Origin> removedObjects,
            List<ElementRef> cited,
            Predicate<Mention> ignored,
            Optional<String> keptDeclaration) {}

    private static Cascade clientCascade(final RealmDefinition realm, final String clientId) {
        List<Defined<?>> copies = realm.clients().stream()
                .filter(defined -> defined.definition().clientId().raw().equals(clientId))
                .<Defined<?>>map(defined -> defined)
                .toList();
        if (copies.isEmpty()) {
            throw new UnknownClientException(clientId);
        }
        List<DeletionPlan.Deleted> deleted = new ArrayList<>(entries("client " + clientId, copies));
        Set<Origin> removedObjects = origins(copies);

        List<Defined<RoleDefinition>> roles = realm.roles().stream()
                .filter(defined -> ownedBy(defined.definition(), Optional.of(clientId)))
                .toList();
        Map<String, List<Defined<RoleDefinition>>> rolesByFile = roles.stream()
                .collect(Collectors.groupingBy(
                        defined -> defined.origin().file(), LinkedHashMap::new, Collectors.toList()));
        KeyPath rolesKey = new KeyPath(List.of("roles", "client", clientId));
        rolesByFile.forEach((file, inFile) -> {
            List<String> names = names(inFile);
            deleted.add(new DeletionPlan.Deleted(
                    "roles of " + clientId + " (" + names.size() + "): " + String.join(", ", names),
                    inFile.getFirst().origin(),
                    Optional.of(new Removal.Key(file, Optional.empty(), rolesKey))));
        });
        roles.forEach(role -> removedObjects.add(role.origin()));

        List<ElementRef> cited = new ArrayList<>();
        cited.add(ElementRef.client(clientId));
        names(roles).forEach(name -> cited.add(ElementRef.clientRole(clientId, name)));

        boolean others = realm.clients().stream()
                .anyMatch(defined -> !defined.definition().clientId().raw().equals(clientId));
        return new Cascade(
                deleted,
                removedObjects,
                cited,
                mention -> mention.citing().kind() == CitingKind.CLIENT
                        && mention.citing().name().equals(clientId),
                others ? Optional.empty() : Optional.of(kept("clients", "clients", "client")));
    }

    private static Cascade roleCascade(final RealmDefinition realm, final ElementRef element) {
        String name = element.id();
        Optional<String> clientId = element.clientId();
        List<Defined<?>> copies = realm.roles().stream()
                .filter(defined ->
                        defined.definition().name().raw().equals(name) && ownedBy(defined.definition(), clientId))
                .<Defined<?>>map(defined -> defined)
                .toList();
        if (copies.isEmpty()) {
            throw new UnknownRoleException(name, clientId);
        }
        String label =
                clientId.map(client -> "role " + name + " of client " + client).orElse("role " + name);
        boolean others = realm.roles().stream()
                .anyMatch(defined -> ownedBy(defined.definition(), clientId)
                        && !defined.definition().name().raw().equals(name));
        Optional<String> keptDeclaration = others
                ? Optional.empty()
                : Optional.of(clientId.map(client -> kept(
                                "roles of client '" + client + "'",
                                "roles.client.\"" + client + "\"",
                                "role of client '" + client + "'"))
                        .orElseGet(() -> kept("realm roles", "roles.realm", "realm role")));
        return new Cascade(
                entries(label, copies), origins(copies), List.of(element), mention -> false, keptDeclaration);
    }

    private static Cascade groupCascade(final RealmDefinition realm, final String path) {
        List<Defined<?>> copies = realm.groups().stream()
                .filter(defined -> defined.definition().path().equals(path))
                .<Defined<?>>map(defined -> defined)
                .toList();
        if (copies.isEmpty()) {
            throw new UnknownGroupException(path);
        }
        String prefix = path + "/";
        List<Defined<GroupDefinition>> subGroups = realm.groups().stream()
                .filter(defined -> defined.definition().path().startsWith(prefix))
                .toList();
        List<DeletionPlan.Deleted> deleted = new ArrayList<>(entries("group " + path, copies));
        subGroups.forEach(sub -> deleted.add(
                new DeletionPlan.Deleted("sub-group " + sub.definition().path(), sub.origin(), Optional.empty())));
        Set<Origin> removedObjects = origins(copies);
        subGroups.forEach(sub -> removedObjects.add(sub.origin()));

        List<ElementRef> cited = new ArrayList<>();
        cited.add(ElementRef.group(path));
        subGroups.stream()
                .map(sub -> sub.definition().path())
                .distinct()
                .forEach(sub -> cited.add(ElementRef.group(sub)));

        boolean others = realm.groups().stream()
                .map(defined -> defined.definition().path())
                .anyMatch(other -> !other.equals(path) && !other.startsWith(prefix));
        return new Cascade(
                deleted,
                removedObjects,
                cited,
                mention -> false,
                others ? Optional.empty() : Optional.of(kept("groups", "groups", "group")));
    }

    private static DeletionPlan plan(final ElementRef element, final Cascade cascade, final Citations citations) {
        List<DeletionPlan.Deleted> deleted = new ArrayList<>(cascade.deleted());
        Set<Origin> removedObjects = new HashSet<>(cascade.removedObjects());
        List<Citation> safe = citedBy(citations, cascade.cited(), citations::of);

        // the service account of a client goes with it, and its own citations with it
        Optional<String> serviceAccountOf =
                element.kind() == ElementRef.Kind.CLIENT ? Optional.of(element.id()) : Optional.empty();
        Set<Origin> serviceAccounts = new LinkedHashSet<>();
        List<Citation> others = new ArrayList<>();
        for (Citation citation : safe) {
            if (serviceAccountOf.isPresent()
                    && citation.citing().kind() == CitingKind.USER
                    && citation.key().equals(new KeyPath(List.of(SERVICE_ACCOUNT_KEY)))
                    && citation.removal().isPresent()) {
                if (serviceAccounts.add(citation.citing().origin())) {
                    deleted.add(new DeletionPlan.Deleted(
                            "user " + citation.citing().name() + " (service account of " + serviceAccountOf.get() + ")",
                            citation.citing().origin(),
                            citation.removal()));
                }
            } else {
                others.add(citation);
            }
        }
        removedObjects.addAll(serviceAccounts);
        others.stream()
                .map(Citation::removal)
                .flatMap(Optional::stream)
                .filter(Removal.Entry.class::isInstance)
                .map(removal -> ((Removal.Entry) removal).object())
                .forEach(removedObjects::add);
        Set<Removal> removedKeys = others.stream()
                .map(Citation::removal)
                .flatMap(Optional::stream)
                .filter(Removal.Key.class::isInstance)
                .collect(Collectors.toSet());
        Predicate<Citation> goesWithItsHolder = citation ->
                withRemovedObject(citation, removedObjects) || underRemovedClientScopeMappings(citation, removedKeys);

        List<Citation> kept = others.stream().filter(goesWithItsHolder.negate()).toList();
        // a key the cascade removes already, such as roles.client.<clientId> read empty, is not listed twice
        Set<Optional<Removal>> cascaded =
                deleted.stream().map(DeletionPlan.Deleted::removal).collect(Collectors.toSet());
        List<Citation> removed = kept.stream()
                .filter(Citation::removable)
                .filter(citation -> !cascaded.contains(citation.removal()))
                .toList();
        List<Citation> manual =
                kept.stream().filter(citation -> !citation.removable()).toList();
        Set<Citation> known = new HashSet<>(safe);
        List<Citation> uncertain = citedBy(citations, cascade.cited(), citations::possibly).stream()
                .filter(citation -> !known.contains(citation))
                .filter(goesWithItsHolder.negate())
                .toList();
        Set<Mention> wanted = cascade.cited().stream()
                .flatMap(cited -> citations.mentioning(cited).stream())
                .collect(Collectors.toSet());
        List<Mention> mentions = citations.mentions().stream()
                .filter(wanted::contains)
                .filter(cascade.ignored().negate())
                .toList();
        return new DeletionPlan(element, deleted, removed, manual, uncertain, mentions, cascade.keptDeclaration());
    }

    /** A citation written in an object the plan removes, other than the citation that removes that object. */
    private static boolean withRemovedObject(final Citation citation, final Set<Origin> removedObjects) {
        Origin citing = citation.citing().origin();
        return removedObjects.contains(citing) && !citation.removal().equals(Optional.of(new Removal.Entry(citing)));
    }

    /** A role of a mapping of {@code clientScopeMappings.<clientId>} when the plan removes that key in its file. */
    private static boolean underRemovedClientScopeMappings(final Citation citation, final Set<Removal> removedKeys) {
        return citation.citing().kind() == CitingKind.CLIENT_SCOPE_MAPPING
                && citation.key().equals(MAPPING_ROLES)
                && citation.cited()
                        .clientId()
                        .map(clientId -> removedKeys.contains(new Removal.Key(
                                citation.citing().origin().file(),
                                Optional.empty(),
                                new KeyPath(List.of(CLIENT_SCOPE_MAPPINGS, clientId)))))
                        .orElse(false);
    }

    /** The citations of any of the elements, each once, in the order of the index. */
    private static List<Citation> citedBy(
            final Citations citations,
            final List<ElementRef> elements,
            final Function<ElementRef, List<Citation>> citationsOf) {
        Set<Citation> wanted = elements.stream()
                .flatMap(element -> citationsOf.apply(element).stream())
                .collect(Collectors.toSet());
        return citations.citations().stream().filter(wanted::contains).toList();
    }

    private static boolean builtIn(final RealmDefinition realm, final ElementRef element, final BuiltIns builtIns) {
        String id = element.id();
        return switch (element.kind()) {
            case CLIENT -> builtIns.clientIds().contains(id);
            case REALM_ROLE -> builtIns.realmRoles().contains(id) || defaultRoleOf(realm, id);
            case CLIENT_ROLE ->
                builtIns.clientRoles()
                        .getOrDefault(element.clientId().orElseThrow(), Set.of())
                        .contains(id);
            case GROUP, REALM -> false;
        };
    }

    /** {@code default-roles-<realm>}, lowercased; any such role when the name of the realm has a placeholder. */
    private static boolean defaultRoleOf(final RealmDefinition realm, final String name) {
        if (!name.startsWith(DEFAULT_ROLES)) {
            return false;
        }
        return realm.realm()
                .map(value -> value.isTemplated()
                        || name.equals(DEFAULT_ROLES + value.raw().toLowerCase(Locale.ROOT)))
                .orElse(true);
    }

    private static boolean ownedBy(final RoleDefinition role, final Optional<String> clientId) {
        return role.clientId().map(TemplatedValue::raw).equals(clientId);
    }

    private static List<DeletionPlan.Deleted> entries(final String label, final List<Defined<?>> copies) {
        return copies.stream()
                .map(copy ->
                        new DeletionPlan.Deleted(label, copy.origin(), Optional.of(new Removal.Entry(copy.origin()))))
                .toList();
    }

    private static Set<Origin> origins(final List<? extends Defined<? extends ElementDefinition>> copies) {
        return copies.stream().map(Defined::origin).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static List<String> names(final List<Defined<RoleDefinition>> roles) {
        return roles.stream()
                .map(role -> role.definition().name().raw())
                .distinct()
                .toList();
    }

    private static String kept(final String plural, final String key, final String singular) {
        return "The %s stay declared (%s: []): at the next import, Keycloak keeps no %s missing from the files."
                .formatted(plural, key, singular);
    }
}
