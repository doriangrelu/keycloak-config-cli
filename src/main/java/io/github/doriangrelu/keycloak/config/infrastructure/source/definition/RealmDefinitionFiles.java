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

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.doriangrelu.keycloak.config.application.definition.DifferentRealmsInFolderException;
import io.github.doriangrelu.keycloak.config.application.definition.InvalidRealmFolderException;
import io.github.doriangrelu.keycloak.config.application.definition.RealmFolderExistsException;
import io.github.doriangrelu.keycloak.config.application.definition.SingleRealmFolderException;
import io.github.doriangrelu.keycloak.config.application.definition.UnknownRealmFolderException;
import io.github.doriangrelu.keycloak.config.application.definition.port.RealmDefinitions;
import io.github.doriangrelu.keycloak.config.application.importation.ImportFile;
import io.github.doriangrelu.keycloak.config.domain.common.DomainException;
import io.github.doriangrelu.keycloak.config.domain.definition.ClientDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.DefaultRole;
import io.github.doriangrelu.keycloak.config.domain.definition.Defined;
import io.github.doriangrelu.keycloak.config.domain.definition.DefinitionFormat;
import io.github.doriangrelu.keycloak.config.domain.definition.ElementDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.ElementType;
import io.github.doriangrelu.keycloak.config.domain.definition.GroupDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.KeyTarget;
import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.RealmDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.ReorganizationPlan;
import io.github.doriangrelu.keycloak.config.domain.definition.RoleDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.StandardLayout;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import io.github.doriangrelu.keycloak.config.domain.definition.UnreadableFile;
import io.github.doriangrelu.keycloak.config.domain.definition.WrittenKeys;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citation;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citations;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Mention;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Removal;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ComparableKeys;
import io.github.doriangrelu.keycloak.config.domain.definition.diff.ElementRef;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.ElementKeys;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyChange;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyValue;
import io.github.doriangrelu.keycloak.config.domain.environment.EnvironmentSelection;
import io.github.doriangrelu.keycloak.config.infrastructure.source.FileLocations;
import io.github.doriangrelu.keycloak.config.infrastructure.source.ImportFileReader;
import io.github.doriangrelu.keycloak.config.infrastructure.source.MustacheTemplates;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * The realm definitions of a root folder: one folder per realm, its files split by type, in YAML or JSON (ADR-008).
 * Each file is read before rendering; a file that cannot be read is reported, and the others are read.
 */
public final class RealmDefinitionFiles implements RealmDefinitions {

    private static final int MAX_FORMAT_PASSES = 4;
    private static final ObjectMapper EXTRACTED_MAPPER = new ObjectMapper();
    private static final TypeReference<LinkedHashMap<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final Path root;

    public RealmDefinitionFiles(final Path root) {
        this.root = Objects.requireNonNull(root, "root");
    }

    @Override
    public List<ImportFile> importFiles(
            final String folder, final Map<String, String> values, final Optional<EnvironmentSelection> selection) {
        Objects.requireNonNull(values, "values");
        Objects.requireNonNull(selection, "selection");
        return renderedFiles(folder, values, selection, List.of());
    }

    @Override
    public List<ImportFile> importFilesWith(
            final String folder,
            final ElementDefinition element,
            final Map<String, String> values,
            final Optional<EnvironmentSelection> selection) {
        Objects.requireNonNull(element, "element");
        Objects.requireNonNull(values, "values");
        Objects.requireNonNull(selection, "selection");
        Path directory = directoryOf(folder);
        requireFolder(folder, directory);
        // The same edit as save, kept in memory
        Edit edit = edit(folder, element, Optional.empty(), ElementKeys.empty(), true);
        return renderedFiles(
                folder,
                values,
                selection,
                List.of(new Written(directory.resolve(edit.name()), edit.tree().render())));
    }

    @Override
    public List<ImportFile> importFilesWithout(
            final String folder,
            final List<Removal> removals,
            final Map<String, String> values,
            final Optional<EnvironmentSelection> selection) {
        Objects.requireNonNull(removals, "removals");
        Objects.requireNonNull(values, "values");
        Objects.requireNonNull(selection, "selection");
        Path directory = directoryOf(folder);
        requireFolder(folder, directory);
        // The same removals as remove, kept in memory
        List<Written> written = new ArrayList<>();
        withoutRemoved(directory, removals)
                .forEach((name, content) -> written.add(new Written(directory.resolve(name), content)));
        return renderedFiles(folder, values, selection, written);
    }

    @Override
    public List<String> remove(final String folder, final List<Removal> removals) {
        Objects.requireNonNull(removals, "removals");
        Path directory = directoryOf(folder);
        requireFolder(folder, directory);
        // Every file is computed before anything is written
        Map<String, String> contents = withoutRemoved(directory, removals);
        contents.forEach((name, content) -> writeFile(directory.resolve(name), content));
        return List.copyOf(contents.keySet());
    }

    @Override
    public List<String> changeKeys(final String folder, final Map<KeyTarget, List<KeyChange>> changes) {
        Objects.requireNonNull(changes, "changes");
        Path directory = directoryOf(folder);
        requireFolder(folder, directory);
        // Every file is computed before anything is written
        Map<String, String> contents = withChangedKeys(directory, changes);
        contents.forEach((name, content) -> writeFile(directory.resolve(name), content));
        return List.copyOf(contents.keySet());
    }

    /** The files the changes change, by name, sorted: each rewritten once from its tree, all its changes applied. */
    private static Map<String, String> withChangedKeys(
            final Path directory, final Map<KeyTarget, List<KeyChange>> changes) {
        Map<String, String> contents = new TreeMap<>();
        for (String name :
                new TreeSet<>(changes.keySet().stream().map(KeyTarget::file).toList())) {
            String original = readFile(directory.resolve(name));
            DocumentTree tree = DocumentTrees.parse(name, original);
            TreeObject root = tree.root();
            changes.forEach((target, keys) -> {
                if (!target.file().equals(name)) {
                    return;
                }
                TreeObject holder = switch (target) {
                    case KeyTarget.Realm ignored -> root;
                    case KeyTarget.Element element ->
                        KeyViews.objectAt(root, element.origin())
                                .orElseThrow(() -> new IllegalStateException("No element is written in " + name
                                        + " at line " + element.origin().line() + ", column "
                                        + element.origin().column()));
                };
                keys.forEach(change -> KeyViews.change(holder, change));
            });
            String content = tree.render();
            if (!content.equals(original)) {
                contents.put(name, content);
            }
        }
        return contents;
    }

    @Override
    public Map<String, ElementKeys> realmKeysByFile(final String folder) {
        Map<String, ElementKeys> keys = new LinkedHashMap<>();
        Path directory = directoryOf(folder);
        for (Path file : definitionFiles(directory)) {
            String name = RealmFiles.relativeName(directory, file);
            try {
                keys.put(
                        name,
                        new ElementKeys(KeyViews.realm(
                                DocumentTrees.parse(name, readFile(file)).root())));
            } catch (UnreadableDocumentException e) {
                // A file that cannot be read has no key to show
            }
        }
        return keys;
    }

    @Override
    public Optional<String> realmFile(final String folder) {
        Path directory = directoryOf(folder);
        List<String> names = new ArrayList<>(definitionFiles(directory).stream()
                .map(file -> RealmFiles.relativeName(directory, file))
                .filter(name -> EnvironmentSelection.environmentOf(name).isEmpty())
                .toList());
        names.sort(null);
        for (String name : names) {
            try {
                if (DocumentTrees.parse(name, readFile(directory.resolve(name)))
                        .root()
                        .has("realm")) {
                    return Optional.of(name);
                }
            } catch (UnreadableDocumentException e) {
                // A file the shell cannot read holds nothing it can write to
            }
        }
        return Optional.empty();
    }

    /** The files a removal changes, by name, sorted: each rewritten once from its tree, all its removals applied. */
    private static Map<String, String> withoutRemoved(final Path directory, final List<Removal> removals) {
        Map<String, String> contents = new TreeMap<>();
        for (String name : new TreeSet<>(removals.stream().map(Removals::fileOf).toList())) {
            String original = readFile(directory.resolve(name));
            DocumentTree tree = DocumentTrees.parse(name, original);
            Removals.apply(tree.root(), name, removals);
            String content = tree.render();
            if (!content.equals(original)) {
                contents.put(name, content);
            }
        }
        return contents;
    }

    /** A file as {@link #save} would write it. */
    private record Written(Path file, String content) {}

    private void requireFolder(final String folder, final Path directory) {
        if (!Files.isDirectory(directory) || !isRealmFolder(folder)) {
            throw new UnknownRealmFolderException(folder);
        }
    }

    /**
     * The files the import reads for the folder, rendered; each file {@code written} replaces the file of the same
     * name, or is added in the import order when the folder has no such file.
     */
    private List<ImportFile> renderedFiles(
            final String folder,
            final Map<String, String> values,
            final Optional<EnvironmentSelection> selection,
            final List<Written> written) {
        Path directory = directoryOf(folder);
        requireFolder(folder, directory);
        List<Path> realmFiles = RealmFiles.realmFiles(directory);
        requireOneRealm(folderName(directory, folder), directory, realmFiles);
        // The import defaults: no exclusion, hidden files ignored
        FileLocations locations = new FileLocations(new PathMatchingResourcePatternResolver(), List.of(), false);
        // Only the files that declare the realm: the others (the targets of the shell) are no import file
        List<String> fileLocations =
                realmFiles.stream().map(file -> file.toUri().toString()).toList();
        // The files are read one by one, and all come from the folder
        String location = directory.toUri() + "*";
        MustacheTemplates templates = new MustacheTemplates(values);
        if (written.isEmpty()) {
            return new ImportFileReader(locations, Optional.of(templates))
                    .readQuietly(fileLocations, selection).stream()
                            .map(file -> new ImportFile(location, file.name(), file.content()))
                            .toList();
        }
        List<ImportFile> files = new ArrayList<>(
                new ImportFileReader(locations, Optional.empty()).readQuietly(fileLocations, selection));
        // Compared by path in the realm folder: files of two sub-folders may share a simple name
        Path absolute = directory.toAbsolutePath();
        for (Written each : written) {
            String name = RealmFiles.relativeName(absolute, each.file().toAbsolutePath());
            boolean replaced = false;
            for (int i = 0; i < files.size(); i++) {
                ImportFile file = files.get(i);
                if (fileName(absolute, file).equals(name)) {
                    files.set(i, new ImportFile(location, file.name(), each.content()));
                    replaced = true;
                }
            }
            if (!replaced && selection.map(chosen -> chosen.retains(name)).orElse(true)) {
                String added = each.file().toFile().toURI().toString();
                // The files are in the import order: the new one goes where that order puts it
                int rank = 0;
                while (rank < files.size() && sortKey(files.get(rank)).compareTo(added) <= 0) {
                    rank++;
                }
                files.add(rank, new ImportFile(location, added, each.content()));
            }
        }
        return files.stream()
                .map(file -> new ImportFile(location, file.name(), templates.render(file.name(), file.content())))
                .toList();
    }

    /** The name of an import file in the form of {@link java.io.File#toURI()}, the form the new file is named with. */
    private static String sortKey(final ImportFile file) {
        return Path.of(URI.create(file.name())).toFile().toURI().toString();
    }

    /** The path of the file in the realm folder, decoded: the name of an import file is a URI, where a space is {@code %20}. */
    private static String fileName(final Path directory, final ImportFile file) {
        return RealmFiles.relativeName(directory, Path.of(URI.create(file.name())));
    }

    /** The folder as the realm reports it: the name of the root for the folder of a single realm. */
    private String folderName(final Path directory, final String folder) {
        return directory.equals(this.root) ? rootName() : folder;
    }

    /**
     * Checks the files of a realm folder declare one realm, the values of {@code realm} compared as written, before
     * rendering. A file that cannot be read before rendering is not compared.
     */
    private static void requireOneRealm(final String folder, final Path directory, final List<Path> files) {
        Map<String, List<String>> filesByRealm = new LinkedHashMap<>();
        for (Path file : files) {
            String name = RealmFiles.relativeName(directory, file);
            try {
                DocumentTrees.parse(name, Files.readString(file, StandardCharsets.UTF_8))
                        .root()
                        .text("realm")
                        .ifPresent(realm -> filesByRealm
                                .computeIfAbsent(realm, ignored -> new ArrayList<>())
                                .add(name));
            } catch (UnreadableDocumentException | DomainException | IOException e) {
                // Not compared: the files that cannot be read are reported by loading
            }
        }
        requireOneRealm(folder, filesByRealm);
    }

    private static void requireOneRealm(final String folder, final Map<String, List<String>> filesByRealm) {
        if (filesByRealm.size() > 1) {
            throw new DifferentRealmsInFolderException(folder, filesByRealm);
        }
    }

    @Override
    public Optional<String> singleRealmFolder() {
        // The sub-folders belong to the realm of the root: whether they declare the same realm is checked on loading
        return rootDeclaresRealm() ? Optional.of(rootName()) : Optional.empty();
    }

    @Override
    public List<String> folders() {
        return singleRealmFolder().map(List::of).orElseGet(this::realmFolderNames);
    }

    /** The sub-folders of the root that hold a realm file, sorted. */
    private List<String> realmFolderNames() {
        if (!Files.isDirectory(this.root)) {
            return List.of();
        }
        try (Stream<Path> children = Files.list(this.root)) {
            return children.filter(Files::isDirectory)
                    .filter(path -> !path.getFileName().toString().startsWith("."))
                    .filter(RealmFiles::holdsRealmFile)
                    .map(path -> path.getFileName().toString())
                    .sorted()
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The names of every entry of the root, realm folder or not: a new realm folder must not collide with one. */
    private List<String> existingNames() {
        if (!Files.isDirectory(this.root)) {
            return List.of();
        }
        try (Stream<Path> children = Files.list(this.root)) {
            return children.map(path -> path.getFileName().toString()).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public boolean holdsEntry(final String folder) {
        return folder != null && existingNames().stream().anyMatch(existing -> existing.equalsIgnoreCase(folder));
    }

    private boolean rootDeclaresRealm() {
        return Files.isDirectory(this.root) && RealmFiles.holdsRealmFile(this.root);
    }

    /** The name of the root folder, which identifies it when it is the folder of a single realm. */
    private String rootName() {
        Path name = this.root.toAbsolutePath().normalize().getFileName();
        return name == null ? "." : name.toString();
    }

    /**
     * The directory of a realm folder, empty when the folder is not one: the root for the folder of a single realm (by
     * its name or {@code "."}), else the sub-folder of this name when it holds a realm file. Only the folder asked for is
     * read, not every sub-folder of the root.
     */
    private Optional<Path> realmDirectory(final String folder) {
        if (rootDeclaresRealm()) {
            String single = rootName();
            return single.equals(folder) || ".".equals(folder) ? Optional.of(this.root) : Optional.empty();
        }
        // The name of the entry as the file system spells it: a variant of the case is not the folder
        if (folder == null || folder.startsWith(".") || !existingNames().contains(folder)) {
            return Optional.empty();
        }
        Path directory = this.root.resolve(folder);
        return Files.isDirectory(directory) && RealmFiles.holdsRealmFile(directory)
                ? Optional.of(directory)
                : Optional.empty();
    }

    /** The folder a realm name designates; the folder itself, resolved under the root, when it is no realm folder. */
    private Path directoryOf(final String folder) {
        return realmDirectory(folder).orElseGet(() -> this.root.resolve(folder));
    }

    /** A realm is created as a sub-folder of the root, which the folder of a single realm does not allow. */
    private void refuseSingleRealmFolder() {
        singleRealmFolder().ifPresent(name -> {
            throw new SingleRealmFolderException(name);
        });
    }

    private boolean isRealmFolder(final String folder) {
        return realmDirectory(folder).isPresent();
    }

    @Override
    public Optional<RealmDefinition> load(final String folder) {
        Optional<Path> found = realmDirectory(folder);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        Path directory = found.get();
        // "." designates the root: the realm is known by the name of the root folder
        String realmFolder = folderName(directory, folder);
        Map<String, List<String>> filesByRealm = new LinkedHashMap<>();
        Optional<TemplatedValue> realm = Optional.empty();
        List<Defined<ClientDefinition>> clients = new ArrayList<>();
        List<Defined<RoleDefinition>> roles = new ArrayList<>();
        List<Defined<GroupDefinition>> groups = new ArrayList<>();
        Set<ElementType> declared = EnumSet.noneOf(ElementType.class);
        boolean declaresRealmRoles = false;
        Set<String> declaredRoleClients = new LinkedHashSet<>();
        List<UnreadableFile> unreadable = new ArrayList<>();
        for (Path file : definitionFiles(directory)) {
            String name = RealmFiles.relativeName(directory, file);
            try {
                TreeObject document = DocumentTrees.parse(name, Files.readString(file, StandardCharsets.UTF_8))
                        .root();
                Optional<String> realmName = document.text("realm");
                realmName.ifPresent(value -> filesByRealm
                        .computeIfAbsent(value, ignored -> new ArrayList<>())
                        .add(name));
                if (realm.isEmpty()) {
                    realm = realmName.map(TemplatedValue::of);
                }
                if (document.has(ElementType.CLIENT.key())) {
                    declared.add(ElementType.CLIENT);
                    for (TreeObject client : document.objects(ElementType.CLIENT.key())) {
                        clients.add(new Defined<>(
                                ClientKeys.read(client), new Origin(name, client.line(), client.column())));
                    }
                }
                if (declares(document, ElementType.ROLE)) {
                    declared.add(ElementType.ROLE);
                    TreeObject declaredRoles =
                            document.object(ElementType.ROLE.key()).orElseThrow();
                    declaresRealmRoles |= declaredRoles.has("realm");
                    declaredRoles
                            .object("client")
                            .ifPresent(roleClients -> declaredRoleClients.addAll(
                                    roleClients.objectLists().keySet()));
                    roles.addAll(RoleKeys.read(
                            document.object(ElementType.ROLE.key()).orElseThrow(), name));
                }
                if (document.has(ElementType.GROUP.key())) {
                    declared.add(ElementType.GROUP);
                    groups.addAll(GroupKeys.read(document.objects(ElementType.GROUP.key()), name));
                }
            } catch (UnreadableDocumentException e) {
                unreadable.add(new UnreadableFile(name, e.line(), e.reason()));
            } catch (DomainException e) {
                unreadable.add(new UnreadableFile(name, 1, e.getMessage()));
            } catch (IOException e) {
                unreadable.add(new UnreadableFile(name, 1, "cannot be read: " + e.getMessage()));
            }
        }
        requireOneRealm(realmFolder, filesByRealm);
        return Optional.of(new RealmDefinition(
                realmFolder,
                realm,
                clients,
                roles,
                groups,
                declared,
                declaresRealmRoles,
                declaredRoleClients,
                unreadable));
    }

    @Override
    public List<String> unformattedFiles(final String folder) {
        List<String> unformatted = new ArrayList<>();
        Path directory = directoryOf(folder);
        for (Path file : definitionFiles(directory)) {
            String name = RealmFiles.relativeName(directory, file);
            String content = readFile(file);
            if (!DocumentTrees.parse(name, content).render().equals(content)) {
                unformatted.add(name);
            }
        }
        return unformatted;
    }

    @Override
    public List<String> format(final String folder) {
        List<String> changed = new ArrayList<>();
        Path directory = directoryOf(folder);
        for (Path file : definitionFiles(directory)) {
            String name = RealmFiles.relativeName(directory, file);
            String original = readFile(file);
            String formatted = formatted(name, original);
            if (!formatted.equals(original)) {
                writeFile(file, formatted);
                changed.add(name);
            }
        }
        return changed;
    }

    @Override
    public Map<String, String> sources(final String folder) {
        Map<String, String> sources = new LinkedHashMap<>();
        Path directory = directoryOf(folder);
        for (Path file : definitionFiles(directory)) {
            sources.put(RealmFiles.relativeName(directory, file), readFile(file));
        }
        return sources;
    }

    @Override
    public Map<String, String> sourcesWith(final String folder, final ElementDefinition element) {
        Objects.requireNonNull(element, "element");
        requireFolder(folder, directoryOf(folder));
        // The same edit as save, kept in memory
        Edit edit = edit(folder, element, Optional.empty(), ElementKeys.empty(), true);
        Map<String, String> sources = new LinkedHashMap<>(sources(folder));
        sources.put(edit.name(), edit.tree().render());
        return sources;
    }

    @Override
    public Optional<String> fileOf(final String folder, final ElementType type) {
        Path directory = directoryOf(folder);
        for (Path file : definitionFiles(directory)) {
            String name = RealmFiles.relativeName(directory, file);
            // A file of an environment is never the target of a new element
            if (EnvironmentSelection.environmentOf(name).isPresent()) {
                continue;
            }
            try {
                if (declares(DocumentTrees.parse(name, readFile(file)).root(), type)) {
                    return Optional.of(name);
                }
            } catch (UnreadableDocumentException e) {
                // A file the shell cannot read holds nothing it can write to
            }
        }
        return Optional.empty();
    }

    @Override
    public String save(
            final String folder,
            final ElementDefinition definition,
            final Optional<Origin> existing,
            final ElementKeys added) {
        Edit edit = edit(folder, definition, existing, added, true);
        writeFile(directoryOf(folder).resolve(edit.name()), edit.tree().render());
        return edit.name();
    }

    @Override
    public ElementKeys preview(
            final String folder,
            final ElementDefinition definition,
            final Optional<Origin> existing,
            final ElementKeys added) {
        Edit edit = edit(folder, definition, existing, added, false);
        return switch (definition) {
            case ClientDefinition ignored -> KeyViews.client(edit.element());
            case RoleDefinition role ->
                KeyViews.role(edit.element(), role.clientId().map(TemplatedValue::raw));
            case GroupDefinition group -> KeyViews.group(edit.element(), group.path());
        };
    }

    @Override
    public Map<Origin, ElementKeys> elementKeys(final String folder) {
        Map<Origin, ElementKeys> keys = new LinkedHashMap<>();
        Path directory = directoryOf(folder);
        for (Path file : definitionFiles(directory)) {
            String name = RealmFiles.relativeName(directory, file);
            try {
                keys.putAll(KeyViews.elements(
                        name, DocumentTrees.parse(name, readFile(file)).root()));
            } catch (UnreadableDocumentException e) {
                // A file that cannot be read has no element to show
            }
        }
        return keys;
    }

    @Override
    public Map<Origin, WrittenKeys> writtenKeys(final String folder) {
        Map<Origin, WrittenKeys> keys = new LinkedHashMap<>();
        Path directory = directoryOf(folder);
        for (Path file : definitionFiles(directory)) {
            String name = RealmFiles.relativeName(directory, file);
            try {
                keys.putAll(KeyViews.writtenElements(
                        name, DocumentTrees.parse(name, readFile(file)).root()));
            } catch (UnreadableDocumentException e) {
                // A file that cannot be read has no element to show
            }
        }
        return keys;
    }

    @Override
    public Map<String, WrittenKeys> realmWrittenKeys(final String folder) {
        Map<String, WrittenKeys> keys = new LinkedHashMap<>();
        Path directory = directoryOf(folder);
        for (Path file : definitionFiles(directory)) {
            String name = RealmFiles.relativeName(directory, file);
            try {
                WrittenKeys written = KeyViews.writtenRealm(
                        DocumentTrees.parse(name, readFile(file)).root());
                if (!written.values().isEmpty()) {
                    keys.put(name, written);
                }
            } catch (UnreadableDocumentException e) {
                // A file that cannot be read has no setting to show
            }
        }
        return keys;
    }

    @Override
    public Citations citations(final String folder) {
        Path directory = directoryOf(folder);
        Map<String, TreeObject> documents = new LinkedHashMap<>();
        for (Path file : definitionFiles(directory)) {
            String name = RealmFiles.relativeName(directory, file);
            try {
                documents.put(name, DocumentTrees.parse(name, readFile(file)).root());
            } catch (UnreadableDocumentException e) {
                // A file that cannot be read cites nothing the shell can see
            }
        }
        // The role of a mapper names its client by its identifier: every client of the folder is known first
        Set<String> clientIds = new LinkedHashSet<>();
        documents.values().forEach(document -> clientIds.addAll(CitationKeys.clientIds(document)));
        List<Citation> citations = new ArrayList<>();
        List<Mention> mentions = new ArrayList<>();
        documents.forEach((name, document) -> {
            Citations read = CitationKeys.read(name, document, clientIds);
            citations.addAll(read.citations());
            mentions.addAll(read.mentions());
        });
        return new Citations(citations, mentions);
    }

    @Override
    public ElementKeys realmKeys(final String folder) {
        Map<KeyPath, KeyValue> keys = new LinkedHashMap<>();
        Path directory = directoryOf(folder);
        for (Path file : definitionFiles(directory)) {
            String name = RealmFiles.relativeName(directory, file);
            try {
                KeyViews.realm(DocumentTrees.parse(name, readFile(file)).root()).forEach(keys::putIfAbsent);
            } catch (UnreadableDocumentException e) {
                // A file that cannot be read has no key to show
            }
        }
        return new ElementKeys(keys);
    }

    @Override
    public Optional<ComparableKeys> comparableKeys(
            final String folder, final ElementRef ref, final Map<String, String> values) {
        Objects.requireNonNull(ref, "ref");
        Objects.requireNonNull(values, "values");
        Path directory = directoryOf(folder);
        requireFolder(folder, directory);
        ComparableViews.Side side = new ComparableViews.Side.Files(values);
        Map<KeyPath, KeyViews.Flat> realm = new LinkedHashMap<>();
        for (Path file : definitionFiles(directory)) {
            String name = RealmFiles.relativeName(directory, file);
            TreeObject document;
            try {
                document = DocumentTrees.parse(name, readFile(file)).root();
            } catch (UnreadableDocumentException e) {
                // A file that cannot be read holds nothing to compare
                continue;
            }
            Optional<Map<KeyPath, KeyViews.Flat>> found = ComparableViews.find(document, ref, side);
            if (ref.kind() == ElementRef.Kind.REALM) {
                found.orElseThrow().forEach(realm::putIfAbsent);
            } else if (found.isPresent()) {
                return Optional.of(new ComparableKeys(ComparableViews.values(found.get(), side)));
            }
        }
        if (ref.kind() == ElementRef.Kind.REALM) {
            return Optional.of(new ComparableKeys(ComparableViews.values(realm, side)));
        }
        return Optional.empty();
    }

    @Override
    public Optional<ComparableKeys> comparableKeys(final String document, final ElementRef ref) {
        Objects.requireNonNull(document, "document");
        Objects.requireNonNull(ref, "ref");
        ComparableViews.Side side = new ComparableViews.Side.Document();
        TreeObject root = DocumentTrees.parse("realm.json", document).root();
        return ComparableViews.find(root, ref, side)
                .map(flat -> new ComparableKeys(ComparableViews.values(flat, side)));
    }

    /**
     * An element written in the tree of its file, in memory: what {@link #save} writes and {@link #preview} shows. A
     * new element in a folder without a file for its type is written in a new document.
     */
    private Edit edit(
            final String folder,
            final ElementDefinition definition,
            final Optional<Origin> existing,
            final ElementKeys added,
            final boolean requireRealm) {
        Path directory = directoryOf(folder);
        String name = existing.map(Origin::file)
                .or(() -> fileOf(folder, definition.type()))
                .orElseGet(
                        () -> definition.type().fileName() + formatOf(directory).extension());
        Path file = directory.resolve(name);
        DocumentTree tree;
        if (Files.exists(file)) {
            tree = DocumentTrees.parse(name, readFile(file));
        } else {
            tree = DocumentTrees.parse(name, "");
            Optional<TemplatedValue> realm = load(folder).flatMap(RealmDefinition::realm);
            if (requireRealm && realm.isEmpty()) {
                throw new IllegalStateException("No file of realm '" + folder + "' gives its name");
            }
            realm.ifPresent(value -> tree.root().setText("realm", value));
        }
        TreeObject root = tree.root();
        TreeObject element = switch (definition) {
            case ClientDefinition client -> {
                TreeObject object = existingOrNew(root, ElementType.CLIENT.key(), existing);
                ClientKeys.write(client, object);
                yield object;
            }
            case RoleDefinition role -> RoleKeys.write(role, root.objectOrCreate(ElementType.ROLE.key()), existing);
            case GroupDefinition group -> GroupKeys.write(group, root, existing);
        };
        KeyViews.write(element, added);
        return new Edit(name, tree, element);
    }

    private record Edit(String name, DocumentTree tree, TreeObject element) {}

    @Override
    public String createRealm(
            final String folder,
            final TemplatedValue realm,
            final DefinitionFormat format,
            final ElementKeys added,
            final Optional<DefaultRole> defaultRole) {
        refuseSingleRealmFolder();
        String name = "00-realm" + format.extension();
        DocumentTree tree = DocumentTrees.parse(name, "");
        tree.root().setText("realm", realm);
        tree.root().setBool("enabled", true);
        KeyViews.write(tree.root(), added);
        try {
            Files.createDirectories(this.root);
            Files.createDirectory(this.root.resolve(folder));
        } catch (FileAlreadyExistsException e) {
            throw new RealmFolderExistsException(folder);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        writeFile(this.root.resolve(folder).resolve(name), tree.render());
        defaultRole.ifPresent(role -> writeDefaultRole(folder, realm, format, role));
        return name;
    }

    /** The default role in {@code roles.realm}, as {@code role create} writes a role, with its composites. */
    private void writeDefaultRole(
            final String folder, final TemplatedValue realm, final DefinitionFormat format, final DefaultRole role) {
        String name = ElementType.ROLE.fileName() + format.extension();
        DocumentTree tree = DocumentTrees.parse(name, "");
        tree.root().setText("realm", realm);
        TreeObject object = RoleKeys.write(
                new RoleDefinition(
                        TemplatedValue.of(role.name()),
                        Optional.empty(),
                        Optional.of(TemplatedValue.of("${role_default-roles}"))),
                tree.root().objectOrCreate(ElementType.ROLE.key()),
                Optional.empty());
        TreeObject composites = object.objectOrCreate("composites");
        composites.setTexts("realm", templated(role.realmComposites()));
        TreeObject clients = composites.objectOrCreate("client");
        role.clientComposites().forEach((clientId, roles) -> clients.setTexts(clientId, templated(roles)));
        writeFile(this.root.resolve(folder).resolve(name), tree.render());
    }

    private static List<TemplatedValue> templated(final List<String> values) {
        return values.stream().map(TemplatedValue::of).toList();
    }

    @Override
    public List<String> createExtractedRealm(
            final String folder, final DefinitionFormat format, final String document) {
        Objects.requireNonNull(format, "format");
        refuseSingleRealmFolder();
        Map<String, Object> keys = parseDocument(document);
        if (folder == null
                || folder.isEmpty()
                || folder.startsWith(".")
                || !this.root.resolve(folder).normalize().equals(this.root.resolve(folder))
                || !this.root.equals(this.root.resolve(folder).getParent())) {
            throw new InvalidRealmFolderException(folder);
        }
        if (existingNames().stream().anyMatch(existing -> existing.equalsIgnoreCase(folder))
                || Files.exists(this.root.resolve(folder))) {
            throw new RealmFolderExistsException(folder);
        }
        // Every file is computed before anything is written
        Map<String, String> contents = new LinkedHashMap<>();
        Object realm = keys.get("realm");
        if (!(realm instanceof String)) {
            throw new IllegalArgumentException("The extracted realm has no \"realm\" name");
        }
        for (String stem : StandardLayout.stems()) {
            String name = stem + format.extension();
            DocumentTree tree = DocumentTrees.parse(name, "");
            // The realm key comes first in every file
            tree.root().put("realm", new PlainEntry(realm));
            boolean content = false;
            for (Map.Entry<String, Object> key : keys.entrySet()) {
                if (key.getKey().equals("realm")
                        || !StandardLayout.fileStemOf(key.getKey()).equals(stem)) {
                    continue;
                }
                if (!stem.equals(StandardLayout.stems().getFirst()) && isEmpty(key.getValue())) {
                    continue;
                }
                tree.root().put(key.getKey(), new PlainEntry(key.getValue()));
                content = true;
            }
            if (content || stem.equals(StandardLayout.stems().getFirst())) {
                contents.put(name, tree.render());
            }
        }
        writeAllOrNothing(folder, contents);
        return List.copyOf(contents.keySet());
    }

    private static Map<String, Object> parseDocument(final String document) {
        try {
            return EXTRACTED_MAPPER.readValue(Objects.requireNonNull(document, "document"), MAP_TYPE);
        } catch (IOException e) {
            // No cause: its message quotes a part of the document, which may hold secrets
            throw new IllegalArgumentException("The extracted realm is not a JSON object");
        }
    }

    private static boolean isEmpty(final Object value) {
        return value == null
                || value instanceof Collection<?> collection && collection.isEmpty()
                || value instanceof Map<?, ?> map && map.isEmpty();
    }

    /** A value written as it is: the tree rebuilds it from its content. */
    private record PlainEntry(Object plain) implements TreeObject.Entry {}

    /** Writes the files in a temporary folder, then moves it into place: a failure leaves nothing. */
    private void writeAllOrNothing(final String folder, final Map<String, String> contents) {
        Path temporary = null;
        try {
            Files.createDirectories(this.root);
            temporary = Files.createTempDirectory(this.root, ".extract-");
            for (Map.Entry<String, String> file : contents.entrySet()) {
                writeFile(temporary.resolve(file.getKey()), file.getValue());
            }
            // Without ATOMIC_MOVE or REPLACE_EXISTING: an existing folder is refused, never replaced
            Files.move(temporary, this.root.resolve(folder));
        } catch (FileAlreadyExistsException e) {
            deleteTree(temporary);
            throw new RealmFolderExistsException(folder);
        } catch (IOException | RuntimeException e) {
            deleteTree(temporary);
            throw e instanceof RuntimeException runtime ? runtime : new UncheckedIOException((IOException) e);
        }
    }

    private static void deleteTree(final Path directory) {
        if (directory == null || !Files.exists(directory)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(directory)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        } catch (IOException e) {
            // Best effort: the original failure is the one reported
        }
    }

    private static TreeObject existingOrNew(
            final TreeObject root, final String listKey, final Optional<Origin> existing) {
        return existing.flatMap(at -> root.objects(listKey).stream()
                        .filter(found -> found.isAt(at))
                        .findFirst())
                .orElseGet(() -> root.append(listKey));
    }

    private static boolean declares(final TreeObject document, final ElementType type) {
        return switch (type) {
            case CLIENT, GROUP -> document.has(type.key());
            case ROLE ->
                document.object(type.key())
                        .filter(roles -> roles.has("realm") || roles.has("client"))
                        .isPresent();
        };
    }

    /** The format of the realm: the one of its {@code 00-realm} file, else of its first file, else YAML. */
    private static DefinitionFormat formatOf(final Path directory) {
        List<Path> files = definitionFiles(directory);
        return files.stream()
                .filter(file -> file.getFileName().toString().startsWith("00-realm."))
                .findFirst()
                .or(() -> files.stream().findFirst())
                .flatMap(file -> DefinitionFormat.ofFileName(file.getFileName().toString()))
                .orElse(DefinitionFormat.YAML);
    }

    /**
     * The layout of keycloak-config-cli is reached after at most a few rewrites: SnakeYAML moves a comment above a list
     * item into the item on the first one, and keeps it there on the next ones.
     */
    private static String formatted(final String name, final String original) {
        String current = original;
        for (int pass = 0; pass < MAX_FORMAT_PASSES; pass++) {
            String rendered = DocumentTrees.parse(name, current).render();
            if (rendered.equals(current)) {
                requireSameContent(name, original, current);
                return current;
            }
            current = rendered;
        }
        throw new IllegalStateException(
                "The layout of " + name + " is not stable after " + MAX_FORMAT_PASSES + " rewrites");
    }

    private static void requireSameContent(final String name, final String original, final String formatted) {
        if (!PlainContent.of(name, original).equals(PlainContent.of(name, formatted))) {
            throw new IllegalStateException("Formatting " + name + " would change its content");
        }
    }

    static String readFile(final Path file) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static void writeFile(final Path file, final String content) {
        try {
            Files.writeString(file, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static List<Path> definitionFiles(final Path directory) {
        return RealmFiles.realmFiles(directory);
    }

    @Override
    public ReorganizationPlan planReorganization(final String folder) {
        return new Reorganization(directoryOf(folder)).plan();
    }

    @Override
    public List<String> reorganize(final String folder, final ReorganizationPlan plan) {
        return new Reorganization(directoryOf(folder)).apply(plan);
    }
}
