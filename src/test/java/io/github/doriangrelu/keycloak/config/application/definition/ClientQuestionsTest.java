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

import io.github.doriangrelu.keycloak.config.domain.definition.ApplicationType;
import java.util.List;
import org.junit.jupiter.api.Test;

class ClientQuestionsTest {

    @Test
    void theTypesSayWhatEachOneImplies() {
        assertThat(ClientQuestions.TYPES)
                .containsExactly(
                        new Choice<>(
                                ApplicationType.SPA,
                                "Front-end application (SPA, public client)",
                                "runs in the browser, cannot keep a secret · PKCE, no client secret"),
                        new Choice<>(
                                ApplicationType.WEB_APPLICATION,
                                "Web application with a server (confidential client)",
                                "logs users in, the secret stays on the server · authorization code flow"),
                        new Choice<>(
                                ApplicationType.SERVICE,
                                "Service to service (client credentials)",
                                "calls other services with its own rights, no user · service account with a secret"),
                        new Choice<>(
                                ApplicationType.API,
                                "API (resource server)",
                                "logs nobody in, checks the tokens it receives · secret for introspection"));
    }

    @Test
    void theSecretChoicesSayWhatEachOneImplies() {
        assertThat(ClientQuestions.SECRETS)
                .isEqualTo(List.of(
                        new Choice<>(
                                true,
                                "A variable (recommended)",
                                "the secret is given at import, never written in the files · {{name}} in the file"),
                        new Choice<>(
                                false,
                                "None, Keycloak generates it",
                                "read it in the Keycloak console · each environment gets its own")));
    }
}
