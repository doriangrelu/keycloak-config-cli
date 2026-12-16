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

package io.github.doriangrelu.keycloak.config.application.definition.port;

import io.github.doriangrelu.keycloak.config.application.definition.RealmFolderExistsException;
import io.github.doriangrelu.keycloak.config.application.importation.ImportFile;
import io.github.doriangrelu.keycloak.config.application.importation.InvalidImportException;
import io.github.doriangrelu.keycloak.config.domain.definition.DefaultRole;
import io.github.doriangrelu.keycloak.config.domain.definition.DefinitionFormat;
import io.github.doriangrelu.keycloak.config.domain.definition.ElementDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.ElementType;
import io.github.doriangrelu.keycloak.config.domain.definition.KeyTarget;
import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.RealmDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.ReorganizationPlan;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import io.github.doriangrelu.keycloak.config.domain.definition.WrittenKeys;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citations;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Removal;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ComparableKeys;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ElementRef;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.ElementKeys;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyChange;
import io.github.doriangrelu.keycloak.config.domain.environment.EnvironmentSelection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The definitions of the realms: one folder per realm under a root (ADR-008). */
public interface RealmDefinitions {

    /**
     * The folders of the realms, sorted: the sub-folders of the root that hold a realm file, or the root itself when it
     * is the folder of a single realm. Whether the files of a folder declare one realm is checked by {@link #load}.
     */
    List<String> folders();

    /**
     * The name of the root folder when it is the folder of a single realm ({@code "."} designates it too), empty
     * otherwise: the sub-folders of this root belong to its realm.
     */
    Optional<String> singleRealmFolder();

    /**
     * Whether the root already holds an entry of this name, whatever its case: a realm folder, but also an empty
     * folder, a folder that holds no realm file, or a file. A new realm folder must not collide with any of them.
     */
    boolean holdsEntry(String folder);

    /**
     * Every file of the folder of a realm, read before rendering; empty when the folder does not exist.
     *
     * @throws io.github.doriangrelu.keycloak.config.application.definition.DifferentRealmsInFolderException when the files
     *     declare different realms
     */
    Optional<RealmDefinition> load(String folder);

    /** The files of a realm that are not in the layout of keycloak-config-cli yet: writing them would change them. */
    List<String> unformattedFiles(String folder);

    /**
     * Writes every file of a realm in the layout of keycloak-config-cli, until it is stable, without changing its
     * content.
     *
     * @return the files changed
     */
    List<String> format(String folder);

    /** The file of a realm that holds the elements of a type: the first one, by name, that declares it. */
    Optional<String> fileOf(String folder, ElementType type);

    /**
     * Writes an element: in its file when it exists, else in the file that holds its type, else in the standard
     * numbered file of its type, created with the {@code realm} key of the realm. Only the keys the editing model
     * manages are written, then the keys {@code added} that are not written yet: the other keys of the element stay as
     * they are.
     *
     * @param existing where the element is written, when it exists
     * @param added the keys the rules add, written after the keys of the model
     * @return the file written
     */
    String save(String folder, ElementDefinition definition, Optional<Origin> existing, ElementKeys added);

    /**
     * The keys of an element as {@link #save} would write them, without writing anything.
     *
     * @param existing where the element is written, when it exists
     * @param added the keys the rules add
     */
    ElementKeys preview(String folder, ElementDefinition definition, Optional<Origin> existing, ElementKeys added);

    /**
     * The keys of each element read, by origin: the same origins as {@link #load}. The entries come in the order of
     * the files, then by position in each file.
     */
    Map<Origin, ElementKeys> elementKeys(String folder);

    /**
     * The keys written in each element, with their values as written, before rendering: the same origins as
     * {@link #elementKeys}. Only the leaves: an object is flattened, a list of objects is kept whole; no key is added
     * (no default flow for a client, no {@code subGroups} for a group).
     */
    Map<Origin, WrittenKeys> writtenKeys(String folder);

    /**
     * The top-level keys written in each file of the realm, with their values as written, before rendering: by file
     * name, in the order of reading, without {@code clients}, {@code roles} and {@code groups}. A file with no such key
     * is absent, a file that cannot be read is left out.
     */
    Map<String, WrittenKeys> realmWrittenKeys(String folder);

    /**
     * Every citation of the elements of a realm in its files, as written, before rendering: the files that cannot be
     * read are left out. In the order of the files, then of the objects in each file.
     */
    Citations citations(String folder);

    /**
     * The top-level keys of all the files of a realm, without the elements ({@code clients}, {@code roles},
     * {@code groups}) and the other lists of objects.
     */
    ElementKeys realmKeys(String folder);

    /**
     * The view of an element in the files of a realm that {@code diff} compares: its keys flattened as the rules see
     * them (ADR-009), each with its value rendered with the {@code values}, then the default value of its
     * placeholders; {@code Unresolved} when a placeholder has neither, {@code Secret} for a key that holds a secret.
     * An identifier written with placeholders is found by its rendered value. The realm view holds the top-level keys
     * of the realm file of the standard layout. Nothing is written.
     *
     * @param values the explicit value of each variable; a value never appears in an error message
     * @return empty when the files do not hold the element
     * @throws io.github.doriangrelu.keycloak.config.application.definition.UnknownRealmFolderException when the folder
     *     is not a realm of the shell
     */
    Optional<ComparableKeys> comparableKeys(String folder, ElementRef ref, Map<String, String> values);

    /**
     * The same view as {@link #comparableKeys(String, ElementRef, Map)} on a realm document of Keycloak, in the import
     * format, as JSON: a value holding a placeholder stands for a secret, and is {@code Secret}, as is a key that
     * holds a secret.
     *
     * @return empty when the document does not hold the element
     */
    Optional<ComparableKeys> comparableKeys(String document, ElementRef ref);

    /**
     * Creates the folder of a new realm and its {@code 00-realm} file, with the {@code realm} key and {@code enabled},
     * then the keys {@code added}. With a default role, the {@code 30-roles} file declares it in {@code roles.realm}.
     *
     * @return the name of the realm file written
     */
    String createRealm(
            String folder,
            TemplatedValue realm,
            DefinitionFormat format,
            ElementKeys added,
            Optional<DefaultRole> defaultRole);

    /**
     * Creates the folder of a realm extracted from Keycloak, split by the standard layout: {@code 00-realm} with the
     * keys that are not elements, {@code 20-clients}, {@code 30-roles}, {@code 40-groups} and {@code 50-links}, each
     * with the {@code realm} key; a type without content has no file. Every file is computed in memory, then written:
     * on a failure nothing remains.
     *
     * @param document the realm in the import format of Keycloak, as JSON, with its placeholders
     * @return the names of the files written, in the order of the standard files
     * @throws io.github.doriangrelu.keycloak.config.application.definition.InvalidRealmFolderException when the
     *     folder is not a plain name
     * @throws RealmFolderExistsException when the folder exists already, whatever its case
     */
    List<String> createExtractedRealm(String folder, DefinitionFormat format, String document);

    /** The text of each definition file of a realm, as written (comments included), by file name. */
    Map<String, String> sources(String folder);

    /**
     * The text of each definition file of a realm as {@link #sources} gives it, after {@code save(folder, element,
     * Optional.empty(), ElementKeys.empty())}: the file of the element holds it (or is added, as {@code save} would
     * create it). Computed in memory: nothing is written.
     */
    Map<String, String> sourcesWith(String folder, ElementDefinition element);

    /** What reorganizing the files of a realm into the standard layout would do, without writing anything. */
    ReorganizationPlan planReorganization(String folder);

    /**
     * Writes the plan: the keys moved to their standard file, the files renamed, the empty files removed.
     *
     * @return the files written
     */
    List<String> reorganize(String folder, ReorganizationPlan plan);

    /**
     * Removes elements, keys and values from the files of a realm (ADR-015), each file rewritten from its tree, its
     * comments and layout kept. A list stays, even empty, except the list of a client under {@code clientRoles} or
     * {@code composites.client}, removed with its key. What a removal designates and is no longer written is skipped.
     *
     * @return the files written, each once, sorted by name; a file left unchanged is not written
     */
    List<String> remove(String folder, List<Removal> removals);

    /**
     * Writes and removes keys of elements or of the realm in the files of a realm, each file read, changed in memory,
     * then written once, its comments and other keys kept. Setting a key replaces its written value and creates its
     * parent objects; removing a key removes it alone (its parent stays, even empty); a list emptied stays, empty. A key
     * whose parent is not an object is left out. Every file is computed before anything is written.
     *
     * @param changes the changes of each target, applied in order
     * @return the files written, each once, sorted by name; a file left unchanged is not written
     * @throws IllegalStateException when no element is written at the origin of a target: nothing is written
     */
    List<String> changeKeys(String folder, Map<KeyTarget, List<KeyChange>> changes);

    /**
     * The top-level keys of each file of a realm, flattened as {@link #realmKeys} flattens them, by file name, in the
     * order of reading; a file that cannot be read is left out.
     */
    Map<String, ElementKeys> realmKeysByFile(String folder);

    /**
     * The file that holds the keys of the realm not written yet: the first one, by name, that is no file of an
     * environment and declares {@code realm} at its first level.
     */
    Optional<String> realmFile(String folder);

    /**
     * The files of a realm folder, read as the import reads {@code import.files.locations=<folder>} (same order, hidden
     * files ignored), with their placeholders rendered: the {@code values} first, then the default values of the
     * placeholders. Nothing is written.
     *
     * @param values the explicit value of each variable; a value never appears in an error message
     * @throws io.github.doriangrelu.keycloak.config.application.definition.UnknownRealmFolderException when the folder
     *     is not a realm of the shell
     * @throws InvalidImportException when a file cannot be read or a placeholder has no value
     */
    default List<ImportFile> importFiles(final String folder, final Map<String, String> values) {
        return importFiles(folder, values, Optional.empty());
    }

    /**
     * The same files as {@link #importFiles(String, Map)}, those of another environment than the {@code selection}
     * left out before any rendering.
     *
     * @param selection the environment to import; empty when every file is imported
     */
    List<ImportFile> importFiles(String folder, Map<String, String> values, Optional<EnvironmentSelection> selection);

    /**
     * The files the import of a realm folder would read after {@code save(folder, element, Optional.empty(),
     * ElementKeys.empty())}: same order, rendering and errors as {@link #importFiles}, the element written in its file
     * (or in the file {@code save} would create). Computed in memory: nothing is written, no file is created.
     *
     * @param values the explicit value of each variable; a value never appears in an error message
     */
    default List<ImportFile> importFilesWith(
            final String folder, final ElementDefinition element, final Map<String, String> values) {
        return importFilesWith(folder, element, values, Optional.empty());
    }

    /**
     * The same files as {@link #importFilesWith(String, ElementDefinition, Map)}, those of another environment than the
     * {@code selection} left out before any rendering; the file of the element follows the same rule, by its name.
     *
     * @param selection the environment to import; empty when every file is imported
     */
    List<ImportFile> importFilesWith(
            String folder,
            ElementDefinition element,
            Map<String, String> values,
            Optional<EnvironmentSelection> selection);

    /**
     * The files the import of a realm folder would read after {@link #remove}: same order, rendering, environment
     * selection and errors as {@link #importFilesWith}. Computed in memory: nothing is written.
     *
     * @param values the explicit value of each variable; a value never appears in an error message
     * @param selection the environment to import; empty when every file is imported
     */
    List<ImportFile> importFilesWithout(
            String folder,
            List<Removal> removals,
            Map<String, String> values,
            Optional<EnvironmentSelection> selection);
}
