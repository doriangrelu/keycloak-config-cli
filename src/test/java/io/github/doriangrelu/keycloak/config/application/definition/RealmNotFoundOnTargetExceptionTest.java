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

import static org.assertj.core.api.Assertions.assertThat;

import io.github.doriangrelu.keycloak.config.domain.definition.GrantType;
import io.github.doriangrelu.keycloak.config.domain.definition.Target;
import java.time.Duration;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class RealmNotFoundOnTargetExceptionTest {

    private static final Target TARGET = new Target(
            "dev",
            "https://dev.example.org",
            "master",
            "admin-cli",
            GrantType.PASSWORD,
            Optional.of("admin"),
            true,
            Duration.ofSeconds(10));

    @Test
    void theFilesVariantSaysToCheckTheFilesOrImport() {
        assertThat(new RealmNotFoundOnTargetException("shop", TARGET))
                .hasMessage("Realm 'shop' not found on dev:"
                        + " check the 'realm' key of the files, or run 'realm import' to create it");
    }

    @Test
    void theExtractionVariantMentionsNoFile() {
        assertThat(RealmNotFoundOnTargetException.duringExtraction("shop", TARGET))
                .hasMessage("Realm 'shop' not found on dev:"
                        + " check the name of the realm in the Keycloak console of the target");
    }
}
