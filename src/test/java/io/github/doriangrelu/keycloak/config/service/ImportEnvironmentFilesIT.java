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

package io.github.doriangrelu.keycloak.config.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.doriangrelu.keycloak.config.AbstractImportIT;
import io.github.doriangrelu.keycloak.config.application.importation.ImportRealms;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.keycloak.representations.idm.ClientRepresentation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.TestPropertySource;

/** Files named for an environment are imported only in that environment (ADR-012). */
@ExtendWith(OutputCaptureExtension.class)
@TestPropertySource(
        properties = {
            "import.mustache.enabled=true",
            "import.environment.variable=env",
            "import.mustache.variables.env=qua"
        })
class ImportEnvironmentFilesIT extends AbstractImportIT {
    private static final List<String> LOCATIONS = List.of("classpath:import-files/environment-files/*");

    @Test
    @Order(0)
    void theFilesOfQuaAreImportedInQua(final CapturedOutput output) {
        this.importRealms.importFiles(LOCATIONS);

        assertThat(clientIds("qua-environment-files"))
                .contains("app", "qa-tester")
                .doesNotContain("perf");
        assertThat(output.getAll())
                .contains("Skipped for environment 'qua': 3_clients-perf.qa.json (environment 'qa')");
    }

    @Nested
    @Order(1)
    @TestPropertySource(properties = "import.mustache.variables.env=prod")
    class InProd {
        @Autowired
        ImportRealms prodImportRealms;

        @Test
        void theFilesOfQuaAreSkippedInProd(final CapturedOutput output) {
            this.prodImportRealms.importFiles(LOCATIONS);

            assertThat(clientIds("prod-environment-files")).contains("app").doesNotContain("qa-tester", "perf");
            assertThat(output.getAll())
                    .contains("Skipped for environment 'prod': 2_clients-test.qua.json (environment 'qua')")
                    .contains("Skipped for environment 'prod': 3_clients-perf.qa.json (environment 'qa')");
        }
    }

    @Nested
    @Order(2)
    @TestPropertySource(properties = {"import.mustache.variables.env=prod", "import.dry-run=true"})
    class DryRunInProd {
        @Autowired
        ImportRealms dryRunImportRealms;

        @Test
        void theDryRunListsTheSkippedFiles(final CapturedOutput output) {
            this.dryRunImportRealms.importFiles(LOCATIONS);

            assertThat(output.getAll())
                    .contains("Skipped for environment 'prod': 2_clients-test.qua.json (environment 'qua')");
        }
    }

    private List<String> clientIds(final String realm) {
        return this.keycloakProvider.getInstance().realm(realm).clients().findAll().stream()
                .map(ClientRepresentation::getClientId)
                .toList();
    }
}
