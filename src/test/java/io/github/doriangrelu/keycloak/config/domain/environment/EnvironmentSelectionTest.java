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

package io.github.doriangrelu.keycloak.config.domain.environment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class EnvironmentSelectionTest {

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "09-clients-test.qua.json|qua",
                "x.qua.yaml|qua",
                "x.qua.yml|qua",
                "x.qua.YAML|qua",
                "x.QUA.json|QUA",
                "20-app.v2.json|v2",
                "app.qua.backup.json|backup",
                "file:/D:/repo/shop/09-x.qua.json|qua",
                "jar:file:/r.zip!/shop/09-x.qua.json|qua",
                "file:/repo/09%20test.qua.json|qua",
                "C:\\repo\\shop\\09-x.qua.json|qua",
                "https://host/realms/shop.qua.json?ref=main|qua",
                "https://host/realms/shop.qua.json#top|qua",
                "file:/repo/x.r%C3%A9cette.json|récette",
                "file:/repo/a+b.qua.json|qua",
                "file:/repo/bad%zz.qua.json|qua",
                "https://host/realms/shop.qua.json?ref=a/b|qua",
                "https://host/shop.qua.json#x/y|qua"
            })
    void theEnvironmentIsReadFromTheName(String fileName, String expected) {
        assertThat(EnvironmentSelection.environmentOf(fileName)).contains(expected);
    }

    @ParameterizedTest
    @CsvSource({"09-clients.json", "x.qua.txt", "x..json", ".qua.json"})
    void aNameWithoutEnvironmentHasNone(String fileName) {
        assertThat(EnvironmentSelection.environmentOf(fileName)).isEqualTo(Optional.empty());
    }

    @Test
    void aFileOfTheEnvironmentIsRetained() {
        assertThat(new EnvironmentSelection("qua").retains("09-x.qua.json")).isTrue();
    }

    @Test
    void aFileOfAnotherEnvironmentIsNotRetained() {
        assertThat(new EnvironmentSelection("prod").retains("09-x.qua.json")).isFalse();
        assertThat(new EnvironmentSelection("qua").retains("09-x.QUA.json")).isFalse();
    }

    @Test
    void aFileWithoutEnvironmentIsAlwaysRetained() {
        assertThat(new EnvironmentSelection("prod").retains("09-clients.json")).isTrue();
    }

    @Test
    void theSkippedMessageNamesBothEnvironments() {
        assertThat(new EnvironmentSelection("prod").skippedMessage("file:/repo/shop/09-clients-test.qua.json"))
                .isEqualTo("Skipped for environment 'prod': 09-clients-test.qua.json (environment 'qua')");
    }

    @Test
    void theSkippedMessageShowsTheDecodedName() {
        EnvironmentSelection selection = new EnvironmentSelection("prod");
        assertThat(selection.skippedMessage("file:/repo/09%20test.qua.json"))
                .isEqualTo("Skipped for environment 'prod': 09 test.qua.json (environment 'qua')");
        assertThat(selection.skippedMessage("file:/repo/a+b.qua.json"))
                .isEqualTo("Skipped for environment 'prod': a+b.qua.json (environment 'qua')");
    }

    @Test
    void aRetainedFileHasNoSkippedMessage() {
        EnvironmentSelection selection = new EnvironmentSelection("qua");
        assertThatThrownBy(() -> selection.skippedMessage("09-x.qua.json"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void anEnvironmentIsNeverBlank() {
        assertThatThrownBy(() -> new EnvironmentSelection("")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new EnvironmentSelection(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void skippedMessageShowsTheGivenName() {
        assertThat(new EnvironmentSelection("prod")
                        .skippedMessage("clients/09-test.qua.yaml", "clients/09-test.qua.yaml"))
                .isEqualTo("Skipped for environment 'prod': clients/09-test.qua.yaml (environment 'qua')");
    }
}
