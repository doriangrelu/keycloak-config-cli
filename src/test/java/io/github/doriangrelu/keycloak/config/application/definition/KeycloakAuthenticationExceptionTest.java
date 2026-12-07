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

class KeycloakAuthenticationExceptionTest {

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
    void aRefusedLoginSaysWhereToLook() {
        assertThat(new KeycloakAuthenticationException(TARGET, 401, null))
                .hasMessage("Keycloak at https://dev.example.org refused the login to target 'dev'"
                        + " (realm master, client admin-cli, user admin): HTTP 401:"
                        + " check the account of target 'dev' in kcc-targets.yaml and its password"
                        + " (environment variable KCC_DEV_PASSWORD, or typed at connect)");
    }

    @Test
    void aClientTargetNamesItsSecretVariable() {
        Target client = new Target(
                "ci-prod",
                "https://dev.example.org",
                "master",
                "kcc",
                GrantType.CLIENT_CREDENTIALS,
                Optional.empty(),
                true,
                Duration.ofSeconds(10));

        assertThat(new KeycloakAuthenticationException(client, 401, null))
                .hasMessageEndingWith("check the account of target 'ci-prod' in kcc-targets.yaml and its secret"
                        + " (environment variable KCC_CI_PROD_SECRET, or typed at connect)");
    }

    @Test
    void aMissingLoginRealmOrUrlSaysToCheckThem() {
        assertThat(new KeycloakAuthenticationException(TARGET, 404, null))
                .hasMessage("Keycloak at https://dev.example.org has no such login realm or URL for the login"
                        + " to target 'dev' (realm master, client admin-cli, user admin): HTTP 404:"
                        + " check the url and the login realm of target 'dev' in kcc-targets.yaml");
    }
}
