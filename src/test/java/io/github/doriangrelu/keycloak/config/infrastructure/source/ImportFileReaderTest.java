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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.doriangrelu.keycloak.config.application.importation.ImportFile;
import io.github.doriangrelu.keycloak.config.application.importation.InvalidImportException;
import io.github.doriangrelu.keycloak.config.domain.environment.EnvironmentSelection;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

@ExtendWith(OutputCaptureExtension.class)
class ImportFileReaderTest {

    @TempDir
    Path directory;

    private final FileLocations locations =
            new FileLocations(new PathMatchingResourcePatternResolver(), List.of(), false);

    private String file(final String content) throws IOException {
        return Files.writeString(this.directory.resolve("realm.json"), content)
                .toUri()
                .toString();
    }

    @Test
    void filesAreRenderedAsTemplatesWhenTemplatingIsEnabled() throws IOException {
        String location = file("{\"realm\": \"{{realm}}\"}");
        ImportFileReader reader =
                new ImportFileReader(this.locations, Optional.of(new MustacheTemplates(Map.of("realm", "demo"))));

        List<ImportFile> files = reader.read(List.of(location));

        assertThat(files).singleElement().satisfies(file -> {
            assertThat(file.content()).isEqualTo("{\"realm\": \"demo\"}");
            assertThat(file.location()).isEqualTo(location);
            assertThat(file.name()).endsWith("realm.json");
        });
    }

    @Test
    void filesAreLeftAsTheyAreWhenTemplatingIsDisabled() throws IOException {
        String location = file("{\"displayName\": \"{{not a variable}}\"}");
        ImportFileReader reader = new ImportFileReader(this.locations, Optional.empty());

        assertThat(reader.read(List.of(location)))
                .extracting(ImportFile::content)
                .containsExactly("{\"displayName\": \"{{not a variable}}\"}");
    }

    private static final String SKIPPED = "Skipped for environment 'qua': 09-clients-perf.qa.json (environment 'qa')";

    private String environmentFiles() throws IOException {
        Files.writeString(this.directory.resolve("09-clients.json"), "{}");
        Files.writeString(this.directory.resolve("09-clients-test.qua.json"), "{}");
        Files.writeString(this.directory.resolve("09-clients-perf.qa.json"), "{}");
        return this.directory.toUri().toString() + "*";
    }

    private ImportFileReader environmentReader(
            final Map<String, String> variables, final Map<String, String> environment) {
        return new ImportFileReader(
                this.locations,
                Optional.empty(),
                Optional.of(
                        new EnvironmentVariable("env", variables, name -> Optional.ofNullable(environment.get(name)))));
    }

    private static List<String> names(final List<ImportFile> files) {
        return files.stream().map(ImportFile::name).toList();
    }

    @Test
    void onlyTheFilesOfTheEnvironmentAreRead(final CapturedOutput output) throws IOException {
        String location = environmentFiles();

        List<String> names =
                names(environmentReader(Map.of("env", "qua"), Map.of()).read(List.of(location)));

        assertThat(names).hasSize(2);
        assertThat(names).anyMatch(name -> name.endsWith("09-clients.json"));
        assertThat(names).anyMatch(name -> name.endsWith("09-clients-test.qua.json"));
        assertThat(output.getAll()).contains(SKIPPED);
    }

    @Test
    void everyFileIsReadWithoutEnvironmentVariable() throws IOException {
        String location = environmentFiles();

        assertThat(new ImportFileReader(this.locations, Optional.empty()).read(List.of(location)))
                .hasSize(3);
    }

    @Test
    void theEnvironmentComesFromKccVarWhenNoVariableIsSet() throws IOException {
        String location = environmentFiles();

        List<String> names =
                names(environmentReader(Map.of(), Map.of("KCC_VAR_env", "qua")).read(List.of(location)));

        assertThat(names).hasSize(2).noneMatch(name -> name.endsWith(".qa.json"));
    }

    @Test
    void theImportVariableWinsOverKccVar() throws IOException {
        String location = environmentFiles();

        List<String> names = names(environmentReader(Map.of("env", "qua"), Map.of("KCC_VAR_env", "qa"))
                .read(List.of(location)));

        assertThat(names).hasSize(2).noneMatch(name -> name.endsWith(".qa.json"));
    }

    @Test
    void aMissingEnvironmentFailsTheRead() throws IOException {
        String location = environmentFiles();

        assertThatThrownBy(() -> environmentReader(Map.of(), Map.of()).read(List.of(location)))
                .isInstanceOf(InvalidImportException.class)
                .hasMessageContaining("'env'")
                .hasMessageContaining("import.environment.variable")
                .hasMessageContaining("import.mustache.variables.env")
                .hasMessageContaining("KCC_VAR_env");
    }

    @Test
    void anEmptyEnvironmentFailsTheRead() throws IOException {
        String location = environmentFiles();

        assertThatThrownBy(() -> environmentReader(Map.of("env", ""), Map.of()).read(List.of(location)))
                .isInstanceOf(InvalidImportException.class)
                .hasMessageContaining("import.mustache.variables.env");
    }

    @Test
    void aSkippedFileIsNeverRendered() throws IOException {
        Files.writeString(this.directory.resolve("10-x.json"), "{}");
        Files.writeString(this.directory.resolve("10-x.prod.json"), "{{undefinedVar}}");
        ImportFileReader reader = new ImportFileReader(
                this.locations,
                Optional.of(new MustacheTemplates(Map.of())),
                Optional.of(new EnvironmentVariable("env", Map.of("env", "qua"), name -> Optional.empty())));

        assertThat(names(reader.read(List.of(this.directory.toUri().toString() + "*"))))
                .singleElement()
                .satisfies(name -> assertThat(name).endsWith("10-x.json"));
    }

    @Test
    void aLocationNamingAFileOfAnotherEnvironmentIsSkipped(final CapturedOutput output) throws IOException {
        environmentFiles();
        String location =
                this.directory.resolve("09-clients-perf.qa.json").toUri().toString();

        assertThat(environmentReader(Map.of("env", "qua"), Map.of()).read(List.of(location)))
                .isEmpty();
        assertThat(output.getAll()).contains(SKIPPED);
    }

    @Test
    void selectionDoesNotNeedTemplating() throws IOException {
        String location = environmentFiles();

        assertThat(environmentReader(Map.of("env", "qua"), Map.of()).read(List.of(location)))
                .hasSize(2);
    }

    @Test
    void aGivenSelectionSkipsTheFilesOfAnotherEnvironment(final CapturedOutput output) throws IOException {
        String location = environmentFiles();

        List<String> names = names(new ImportFileReader(this.locations, Optional.empty())
                .read(List.of(location), Optional.of(new EnvironmentSelection("qua"))));

        assertThat(names).hasSize(2).noneMatch(name -> name.endsWith(".qa.json"));
        assertThat(output.getAll()).contains(SKIPPED);
    }

    @Test
    void aQuietReadSkipsTheFilesWithoutLoggingThem(final CapturedOutput output) throws IOException {
        String location = environmentFiles();

        List<String> names = names(new ImportFileReader(this.locations, Optional.empty())
                .readQuietly(List.of(location), Optional.of(new EnvironmentSelection("qua"))));

        assertThat(names).hasSize(2).noneMatch(name -> name.endsWith(".qa.json"));
        assertThat(output.getAll()).doesNotContain(SKIPPED);
    }
}
