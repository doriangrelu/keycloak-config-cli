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

package io.github.doriangrelu.keycloak.config.infrastructure.source;

import io.github.doriangrelu.keycloak.config.application.importation.ImportFile;
import io.github.doriangrelu.keycloak.config.application.importation.port.ImportFileSource;
import io.github.doriangrelu.keycloak.config.domain.environment.EnvironmentSelection;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The import files: read from their locations, then prepared. Preparing a file renders it as a Mustache template when
 * templating is enabled (ADR-007); it is left as it is otherwise, since a file may hold <code>{{</code> on purpose.
 */
public final class ImportFileReader implements ImportFileSource {

    private static final Logger LOG = LoggerFactory.getLogger(ImportFileReader.class);

    private final FileLocations locations;
    private final Optional<MustacheTemplates> templates;
    private final Optional<EnvironmentVariable> environment;

    /** @param templates the templates the files are rendered with; empty when templating is disabled */
    public ImportFileReader(final FileLocations locations, final Optional<MustacheTemplates> templates) {
        this(locations, templates, Optional.empty());
    }

    /**
     * @param templates the templates the files are rendered with; empty when templating is disabled
     * @param environment the variable that gives the environment of the import; empty when every file is imported
     */
    public ImportFileReader(
            final FileLocations locations,
            final Optional<MustacheTemplates> templates,
            final Optional<EnvironmentVariable> environment) {
        this.locations = Objects.requireNonNull(locations, "locations");
        this.templates = Objects.requireNonNull(templates, "templates");
        this.environment = Objects.requireNonNull(environment, "environment");
    }

    @Override
    public List<ImportFile> read(final Collection<String> locations) {
        return read(locations, this.environment.map(EnvironmentVariable::selection));
    }

    /**
     * The files of the locations, those of another environment than the {@code selection} left out (and logged), the
     * others prepared.
     *
     * @param selection the environment to import; empty when every file is imported
     */
    public List<ImportFile> read(final Collection<String> locations, final Optional<EnvironmentSelection> selection) {
        return read(locations, selection, true);
    }

    /**
     * Like {@link #read(Collection, Optional)}, without logging the files left out: for a caller that shows them
     * itself, such as the shell.
     */
    public List<ImportFile> readQuietly(
            final Collection<String> locations, final Optional<EnvironmentSelection> selection) {
        return read(locations, selection, false);
    }

    private List<ImportFile> read(
            final Collection<String> locations, final Optional<EnvironmentSelection> selection, final boolean log) {
        Objects.requireNonNull(selection, "selection");
        return this.locations.read(locations).stream()
                .filter(file -> retained(selection, file, log))
                .map(this::prepare)
                .toList();
    }

    private static boolean retained(
            final Optional<EnvironmentSelection> selection, final ImportFile file, final boolean log) {
        if (selection.isEmpty() || selection.get().retains(file.name())) {
            return true;
        }
        if (log) {
            LOG.info(selection.get().skippedMessage(file.name()));
        }
        return false;
    }

    private ImportFile prepare(final ImportFile file) {
        return this.templates
                .map(templates ->
                        new ImportFile(file.location(), file.name(), templates.render(file.name(), file.content())))
                .orElse(file);
    }
}
