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

package io.github.doriangrelu.keycloak.config.infrastructure.keycloak.normalization;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.doriangrelu.keycloak.config.domain.definition.DefaultRole;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class DefaultRoleBaselineTest {

    private static List<String> texts(final JsonNode array) {
        List<String> texts = new ArrayList<>();
        array.forEach(node -> texts.add(node.asText()));
        return texts;
    }

    @Test
    void theHardenedRoleIsTheReferenceWithoutTheTwoRoles() throws IOException {
        DefaultRole hardened = DefaultRole.hardened("x");
        List<Path> files;
        try (Stream<Path> versions = Files.list(Path.of("src/main/resources/baseline"))) {
            files = versions.map(version -> version.resolve("realm/realm.json"))
                    .filter(Files::exists)
                    .toList();
        }
        assertThat(files).isNotEmpty();
        for (Path file : files) {
            JsonNode role = null;
            for (JsonNode candidate : new ObjectMapper().readTree(file.toFile()).at("/roles/realm")) {
                if (candidate.path("name").asText().toLowerCase(Locale.ROOT).startsWith("default-roles-")) {
                    role = candidate;
                }
            }
            assertThat(role).as(file.toString()).isNotNull();
            JsonNode composites = role.path("composites");
            assertThat(texts(composites.path("realm")))
                    .as(file.toString())
                    .containsExactlyInAnyOrder("offline_access", "uma_authorization");
            assertThat(composites.path("client").size())
                    .as(file.toString())
                    .isEqualTo(hardened.clientComposites().size());
            hardened.clientComposites()
                    .forEach((client, roles) -> assertThat(
                                    texts(composites.path("client").path(client)))
                            .as(file.toString())
                            .containsExactlyInAnyOrderElementsOf(roles));
        }
    }
}
