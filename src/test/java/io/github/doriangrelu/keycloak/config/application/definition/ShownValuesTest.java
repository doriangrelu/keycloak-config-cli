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

import io.github.doriangrelu.keycloak.config.domain.definition.WrittenValue;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ShownValuesTest {

    @Test
    void aSecretWrittenAsItIsIsHidden() {
        assertThat(ShownValues.masked(KeyPath.parse("secret"), new WrittenValue.Text("abc")))
                .isEqualTo(new WrittenValue.Text(ShownValues.HIDDEN));
        assertThat(ShownValues.HIDDEN).isEqualTo("(hidden)");
    }

    @Test
    void aTextOfAKeyIsShownAsTheKeyAllows() {
        assertThat(ShownValues.shownText(KeyPath.parse("attributes.\"client.secret\""), "abc"))
                .isEqualTo(ShownValues.HIDDEN);
        assertThat(ShownValues.shownText(KeyPath.parse("credentials.value"), "abc"))
                .isEqualTo(ShownValues.HIDDEN);
        assertThat(ShownValues.shownText(KeyPath.parse("secret"), "{{s}}")).isEqualTo("{{s}}");
        assertThat(ShownValues.shownText(KeyPath.parse("sslRequired"), "none")).isEqualTo("none");
    }

    @Test
    void aSecretWrittenAsAPlaceholderIsShown() {
        assertThat(ShownValues.masked(KeyPath.parse("secret"), new WrittenValue.Text("{{s}}")))
                .isEqualTo(new WrittenValue.Text("{{s}}"));
    }

    @Test
    void theLastSegmentTellsASecret() {
        assertThat(ShownValues.masked(KeyPath.parse("attributes.\"client.secret\""), new WrittenValue.Text("abc")))
                .isEqualTo(new WrittenValue.Text(ShownValues.HIDDEN));
        assertThat(ShownValues.masked(KeyPath.parse("secret.description"), new WrittenValue.Text("abc")))
                .isEqualTo(new WrittenValue.Text("abc"));
    }

    @Test
    void aTokenIsHiddenButASettingAboutOneIsShown() {
        assertThat(ShownValues.masked(KeyPath.parse("registrationAccessToken"), new WrittenValue.Text("abc")))
                .isEqualTo(new WrittenValue.Text(ShownValues.HIDDEN));
        assertThat(ShownValues.masked(
                        KeyPath.parse("attributes.\"client.use.lightweight.access.token.enabled\""),
                        new WrittenValue.Text("true")))
                .isEqualTo(new WrittenValue.Text("true"));
        assertThat(ShownValues.masked(KeyPath.parse("accessTokenLifespan"), new WrittenValue.Text("300")))
                .isEqualTo(new WrittenValue.Text("300"));
    }

    @Test
    void aSecretIsShownOnlyWhenItIsEntirelyAPlaceholder() {
        assertThat(ShownValues.masked(KeyPath.parse("secret"), new WrittenValue.Text("abc{{x}}")))
                .isEqualTo(new WrittenValue.Text(ShownValues.HIDDEN));
        assertThat(ShownValues.masked(KeyPath.parse("secret"), new WrittenValue.Text("{{x}}")))
                .isEqualTo(new WrittenValue.Text("{{x}}"));
        assertThat(ShownValues.masked(
                        KeyPath.parse("config"), new WrittenValue.Items(List.of(Map.of("clientSecret", "abc{{x}}")))))
                .isEqualTo(new WrittenValue.Items(List.of(Map.of("clientSecret", ShownValues.HIDDEN))));
    }

    @Test
    void aKeyThatIsNoSecretIsShownAsItIs() {
        assertThat(ShownValues.masked(KeyPath.parse("description"), new WrittenValue.Text("abc")))
                .isEqualTo(new WrittenValue.Text("abc"));
    }

    @Test
    void eachTextOfASecretListIsMasked() {
        assertThat(ShownValues.masked(KeyPath.parse("password"), new WrittenValue.Texts(List.of("a", "{{b}}"))))
                .isEqualTo(new WrittenValue.Texts(List.of(ShownValues.HIDDEN, "{{b}}")));
    }

    @Test
    void aSecretInsideAListOfObjectsIsMasked() {
        WrittenValue items = new WrittenValue.Items(List.of(
                Map.of("name", "mapper", "config", Map.of("clientSecret", "x", "other", "y", "apiKey", "{{key}}"))));

        WrittenValue masked = ShownValues.masked(KeyPath.parse("protocolMappers"), items);

        assertThat(masked)
                .isEqualTo(new WrittenValue.Items(List.of(Map.of(
                        "name",
                        "mapper",
                        "config",
                        Map.of("clientSecret", ShownValues.HIDDEN, "other", "y", "apiKey", "{{key}}")))));
    }

    @Test
    void everyValueUnderASecretKeyOfAnObjectIsMasked() {
        WrittenValue items = new WrittenValue.Items(List.of(Map.of("password", List.of("a", "{{b}}"), "n", 3)));

        assertThat(ShownValues.masked(KeyPath.parse("mappers"), items))
                .isEqualTo(new WrittenValue.Items(
                        List.of(Map.of("password", List.of(ShownValues.HIDDEN, "{{b}}"), "n", 3))));
    }

    @Test
    void aKeyEndingWithCredentialIsHidden() {
        assertThat(ShownValues.masked(KeyPath.parse("config.bindCredential"), new WrittenValue.Text("x")))
                .isEqualTo(new WrittenValue.Text(ShownValues.HIDDEN));
        assertThat(ShownValues.masked(KeyPath.parse("config.bindCredential"), new WrittenValue.Text("{{bind}}")))
                .isEqualTo(new WrittenValue.Text("{{bind}}"));
    }

    @Test
    void everyTextUnderACredentialsKeyIsHidden() {
        WrittenValue users = new WrittenValue.Items(List.of(Map.of(
                "username",
                "alice",
                "credentials",
                List.of(Map.of(
                        "type", "password", "value", "x", "secretData", "{\"value\":\"h\"}", "other", "{{p}}")))));

        assertThat(ShownValues.masked(KeyPath.parse("users"), users))
                .isEqualTo(new WrittenValue.Items(List.of(Map.of(
                        "username",
                        "alice",
                        "credentials",
                        List.of(Map.of(
                                "type",
                                ShownValues.HIDDEN,
                                "value",
                                ShownValues.HIDDEN,
                                "secretData",
                                ShownValues.HIDDEN,
                                "other",
                                "{{p}}"))))));
    }
}
