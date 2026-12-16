package io.github.doriangrelu.keycloak.config.application.definition;

import io.github.doriangrelu.keycloak.config.application.definition.port.RealmDefinitions;
import io.github.doriangrelu.keycloak.config.application.importation.ImportFile;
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
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/** One realm in memory, recording what the use cases ask the port to write. */
final class FakeRealmDefinitions implements RealmDefinitions {

    final RealmDefinition realm;
    final List<ImportFile> importFiles = new ArrayList<>();
    final List<ElementDefinition> importedWithElement = new ArrayList<>();
    Map<String, String> importedWith = Map.of();
    final List<Optional<EnvironmentSelection>> selections = new ArrayList<>();
    final List<String> unformatted = new ArrayList<>();
    final Map<ElementType, String> files = new EnumMap<>(ElementType.class);
    final List<String> formatted = new ArrayList<>();
    final List<ElementDefinition> saved = new ArrayList<>();
    final List<String> created = new ArrayList<>();
    final List<ElementKeys> savedKeys = new ArrayList<>();
    final List<ElementKeys> createdKeys = new ArrayList<>();
    final List<Optional<DefaultRole>> createdDefaultRoles = new ArrayList<>();
    final Map<Origin, ElementKeys> elementKeys = new LinkedHashMap<>();
    final Map<Origin, WrittenKeys> writtenKeys = new LinkedHashMap<>();
    final Map<String, WrittenKeys> realmWrittenKeys = new LinkedHashMap<>();
    ElementKeys realmKeys = ElementKeys.empty();
    Citations citations = Citations.none();
    /** The view of each element in the files. */
    final Map<ElementRef, ComparableKeys> comparableInFiles = new LinkedHashMap<>();
    /** The view of each element in each document. */
    final Map<String, Map<ElementRef, ComparableKeys>> comparableInDocuments = new LinkedHashMap<>();
    /** The values the files' view was asked with. */
    Map<String, String> comparedWith = Map.of();

    ElementKeys previewed = ElementKeys.empty();
    ReorganizationPlan plan = new ReorganizationPlan(List.of(), List.of(), List.of());
    List<String> written = List.of();
    Map<String, String> sources = Map.of();
    /** The sources with the element written; the sources when not given. */
    Map<String, String> sourcesWith;

    final List<ReorganizationPlan> reorganized = new ArrayList<>();
    /** The removals received by each call of {@code remove}. */
    final List<List<Removal>> removed = new ArrayList<>();
    /** The files {@code remove} reports written. */
    List<String> removedFiles = List.of();
    /** The removals received by each call of {@code importFilesWithout}. */
    final List<List<Removal>> importedWithout = new ArrayList<>();

    FakeRealmDefinitions(final RealmDefinition realm) {
        this.realm = realm;
    }

    @Override
    public List<ImportFile> importFiles(
            final String folder, final Map<String, String> values, final Optional<EnvironmentSelection> selection) {
        this.importedWith = Map.copyOf(values);
        this.selections.add(selection);
        return List.copyOf(this.importFiles);
    }

    @Override
    public List<ImportFile> importFilesWith(
            final String folder,
            final ElementDefinition element,
            final Map<String, String> values,
            final Optional<EnvironmentSelection> selection) {
        this.importedWithElement.add(element);
        this.importedWith = Map.copyOf(values);
        this.selections.add(selection);
        return List.copyOf(this.importFiles);
    }

    private Optional<String> singleRealmFolder = Optional.empty();

    /** Makes the root the folder of a single realm, named so. */
    FakeRealmDefinitions singleRealmFolder(final String name) {
        this.singleRealmFolder = Optional.of(name);
        return this;
    }

    @Override
    public Optional<String> singleRealmFolder() {
        return this.singleRealmFolder;
    }

    private List<String> folders;
    private boolean differentRealms;
    private final List<String> otherEntries = new ArrayList<>();

    /** Entries of the root that are not realm folders, such as an empty folder or {@code bin}. */
    FakeRealmDefinitions otherEntries(final String... names) {
        this.otherEntries.addAll(List.of(names));
        return this;
    }

    @Override
    public boolean holdsEntry(final String folder) {
        return Stream.concat(folders().stream(), this.otherEntries.stream()).anyMatch(folder::equalsIgnoreCase);
    }

    /** The realm folders of the root, when it holds other ones than the realm. */
    FakeRealmDefinitions folders(final String... names) {
        this.folders = List.of(names);
        return this;
    }

    /** Makes the files of the realm folder declare different realms, which loading refuses. */
    FakeRealmDefinitions differentRealms() {
        this.differentRealms = true;
        return this;
    }

    @Override
    public List<String> folders() {
        if (this.folders != null) {
            return this.folders;
        }
        return List.of(this.realm.folder());
    }

    @Override
    public Optional<RealmDefinition> load(final String folder) {
        if (this.differentRealms) {
            throw new DifferentRealmsInFolderException(
                    folder, Map.of("shop", List.of("00-realm.yaml"), "billing", List.of("billing/00-realm.yaml")));
        }
        return Optional.of(this.realm).filter(found -> found.folder().equals(folder));
    }

    @Override
    public List<String> unformattedFiles(final String folder) {
        return List.copyOf(this.unformatted);
    }

    @Override
    public List<String> format(final String folder) {
        this.formatted.add(folder);
        return List.copyOf(this.unformatted);
    }

    @Override
    public Map<String, String> sourcesWith(final String folder, final ElementDefinition element) {
        return this.sourcesWith == null ? this.sources : this.sourcesWith;
    }

    @Override
    public Map<String, String> sources(final String folder) {
        return this.sources;
    }

    @Override
    public Optional<String> fileOf(final String folder, final ElementType type) {
        return Optional.ofNullable(this.files.get(type));
    }

    @Override
    public String save(
            final String folder,
            final ElementDefinition definition,
            final Optional<Origin> existing,
            final ElementKeys added) {
        this.saved.add(definition);
        this.savedKeys.add(added);
        return existing.map(Origin::file).orElse(definition.type().fileName() + ".yaml");
    }

    @Override
    public String createRealm(
            final String folder,
            final TemplatedValue realm,
            final DefinitionFormat format,
            final ElementKeys added,
            final Optional<DefaultRole> defaultRole) {
        this.created.add(folder);
        this.createdDefaultRoles.add(defaultRole);
        this.createdKeys.add(added);
        return "00-realm" + format.extension();
    }

    final List<String> extracted = new ArrayList<>();

    @Override
    public List<String> createExtractedRealm(
            final String folder, final DefinitionFormat format, final String document) {
        this.extracted.add(folder + ":" + format + ":" + document);
        return List.of("00-realm" + format.extension());
    }

    @Override
    public ElementKeys preview(
            final String folder,
            final ElementDefinition definition,
            final Optional<Origin> existing,
            final ElementKeys added) {
        return this.previewed.with(added);
    }

    @Override
    public Map<Origin, ElementKeys> elementKeys(final String folder) {
        return java.util.Collections.unmodifiableMap(new LinkedHashMap<>(this.elementKeys));
    }

    @Override
    public Map<Origin, WrittenKeys> writtenKeys(final String folder) {
        return Map.copyOf(this.writtenKeys);
    }

    @Override
    public Map<String, WrittenKeys> realmWrittenKeys(final String folder) {
        return new LinkedHashMap<>(this.realmWrittenKeys);
    }

    @Override
    public Citations citations(final String folder) {
        return this.citations;
    }

    @Override
    public ElementKeys realmKeys(final String folder) {
        return this.realmKeys;
    }

    @Override
    public Optional<ComparableKeys> comparableKeys(
            final String folder, final ElementRef ref, final Map<String, String> values) {
        this.comparedWith = Map.copyOf(values);
        return Optional.ofNullable(this.comparableInFiles.get(ref));
    }

    @Override
    public Optional<ComparableKeys> comparableKeys(final String document, final ElementRef ref) {
        return Optional.ofNullable(
                this.comparableInDocuments.getOrDefault(document, Map.of()).get(ref));
    }

    @Override
    public ReorganizationPlan planReorganization(final String folder) {
        return this.plan;
    }

    @Override
    public List<String> reorganize(final String folder, final ReorganizationPlan plan) {
        this.reorganized.add(plan);
        return this.written;
    }

    @Override
    public List<String> remove(final String folder, final List<Removal> removals) {
        this.removed.add(List.copyOf(removals));
        return this.removedFiles;
    }

    /** The changes received by each call of {@code changeKeys}. */
    final List<Map<KeyTarget, List<KeyChange>>> changed = new ArrayList<>();
    /** The files {@code changeKeys} reports written; when null, the files of the targets, sorted. */
    List<String> changedFiles;
    /** What happens to the files when {@code changeKeys} writes them; nothing by default. */
    Runnable onChangeKeys = () -> {};
    /** The top-level keys of each file, by name. */
    final Map<String, ElementKeys> realmKeysByFile = new LinkedHashMap<>();
    /** The file that holds the keys of the realm not written yet. */
    Optional<String> realmFile = Optional.empty();

    @Override
    public List<String> changeKeys(final String folder, final Map<KeyTarget, List<KeyChange>> changes) {
        Map<KeyTarget, List<KeyChange>> copy = new LinkedHashMap<>();
        changes.forEach((target, keys) -> copy.put(target, List.copyOf(keys)));
        this.changed.add(copy);
        this.onChangeKeys.run();
        if (this.changedFiles != null) {
            return this.changedFiles;
        }
        return changes.keySet().stream()
                .map(KeyTarget::file)
                .distinct()
                .sorted()
                .toList();
    }

    @Override
    public Map<String, ElementKeys> realmKeysByFile(final String folder) {
        return new LinkedHashMap<>(this.realmKeysByFile);
    }

    @Override
    public Optional<String> realmFile(final String folder) {
        return this.realmFile;
    }

    @Override
    public List<ImportFile> importFilesWithout(
            final String folder,
            final List<Removal> removals,
            final Map<String, String> values,
            final Optional<EnvironmentSelection> selection) {
        this.importedWithout.add(List.copyOf(removals));
        this.importedWith = Map.copyOf(values);
        this.selections.add(selection);
        return List.copyOf(this.importFiles);
    }
}
