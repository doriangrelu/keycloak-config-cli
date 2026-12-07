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

package io.github.doriangrelu.keycloak.config.infrastructure.keycloak.connection;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.doriangrelu.keycloak.config.AbstractImportIT;
import io.github.doriangrelu.keycloak.config.application.definition.Connection;
import io.github.doriangrelu.keycloak.config.application.definition.RealmNotFoundOnTargetException;
import io.github.doriangrelu.keycloak.config.application.definition.RealmSnapshot;
import io.github.doriangrelu.keycloak.config.domain.definition.GrantType;
import io.github.doriangrelu.keycloak.config.domain.definition.Target;
import io.github.doriangrelu.keycloak.config.infrastructure.cli.ExitCodeResolver;
import io.github.doriangrelu.keycloak.config.infrastructure.cli.ShellAdaptersConfiguration;
import io.github.doriangrelu.keycloak.config.infrastructure.keycloak.normalization.BaselineProvider;
import io.github.doriangrelu.keycloak.config.infrastructure.keycloak.normalization.NormalizationOptions;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.KeycloakBuilder;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.representations.idm.AuthenticatorConfigRepresentation;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.IdentityProviderRepresentation;
import org.keycloak.representations.idm.ProtocolMapperRepresentation;
import org.keycloak.representations.idm.RealmRepresentation;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.testcontainers.containers.GenericContainer;

/** The raw and normalized documents of a realm of a connected target, against the Keycloak of the integration tests. */
@Timeout(value = 180, unit = TimeUnit.SECONDS)
class TargetSnapshotIT {

    private static final GenericContainer<?> KEYCLOAK = AbstractImportIT.KEYCLOAK_CONTAINER;
    private static final String URL = System.getProperty("keycloak.url");
    private static final String ADMIN = KEYCLOAK.getEnvMap().get("KEYCLOAK_ADMIN");
    private static final String ADMIN_PASSWORD = KEYCLOAK.getEnvMap().get("KEYCLOAK_ADMIN_PASSWORD");

    private static final String REALM = "target-snapshot";
    private static final String SHOP_SECRET = "shop-secret-value-4f8a2c";
    private static final String GOOGLE_SECRET = "google-secret-value-9d1e7b";
    private static final String SMTP_PASSWORD = "smtp-password-value-3c6f0a";
    private static final String CAPTCHA_SECRET = "captcha-secret-value-8a3f1d";
    private static final String CAPTCHA_API_KEY = "captcha-api-key-value-2b7e4c";
    private static final String OBSOLETE = "io.github.doriangrelu.keycloak.config.obsolete";
    private static final String MASK = "**********";
    private static final String SIGNING_KEY = privateKey();
    private static final String ENCRYPTION_KEY = privateKey();

    private static final ObjectMapper JSON = new ObjectMapper();

    private static ConfigurableEnvironment mainEnvironment;

    @BeforeAll
    static void createTheRealm() {
        GenericApplicationContext main = new GenericApplicationContext();
        TestPropertyValues.of("run.operation=SHELL").applyTo(main);
        new ConfigDataApplicationContextInitializer().initialize(main);
        mainEnvironment = main.getEnvironment();
        removeTheRealm();
        try (Keycloak admin = admin()) {
            RealmRepresentation realm = new RealmRepresentation();
            realm.setRealm(REALM);
            realm.setEnabled(true);
            realm.setAttributes(Map.of("frontendUrl", "https://sso.example.org", OBSOLETE, "x"));
            realm.setSmtpServer(Map.of(
                    "host", "smtp.example.org",
                    "port", "587",
                    "from", "noreply@example.org",
                    "auth", "true",
                    "user", "mailer",
                    "password", SMTP_PASSWORD));
            admin.realms().create(realm);
            RealmResource created = admin.realm(REALM);

            ClientRepresentation shop = new ClientRepresentation();
            shop.setClientId("shop");
            shop.setPublicClient(false);
            shop.setSecret(SHOP_SECRET);
            shop.setRedirectUris(List.of("https://shop.example.org/*"));
            ProtocolMapperRepresentation audience = new ProtocolMapperRepresentation();
            audience.setName("shop-audience");
            audience.setProtocol("openid-connect");
            audience.setProtocolMapper("oidc-audience-mapper");
            audience.setConfig(Map.of("included.custom.audience", "shop-api", "access.token.claim", "true"));
            shop.setProtocolMappers(List.of(audience));
            created.clients().create(shop).close();
            ClientRepresentation saml = new ClientRepresentation();
            saml.setClientId("https://saml.example.org");
            saml.setProtocol("saml");
            saml.setRedirectUris(List.of("https://saml.example.org/*"));
            saml.setAttributes(Map.of(
                    "saml.client.signature",
                    "true",
                    "saml.encrypt",
                    "true",
                    "saml.signing.private.key",
                    SIGNING_KEY,
                    "saml.encryption.private.key",
                    ENCRYPTION_KEY));
            created.clients().create(saml).close();

            IdentityProviderRepresentation google = new IdentityProviderRepresentation();
            google.setAlias("google");
            google.setProviderId("google");
            google.setEnabled(true);
            google.setFirstBrokerLoginFlowAlias("first broker login");
            google.setConfig(Map.of("clientId", "google-client", "clientSecret", GOOGLE_SECRET));
            created.identityProviders().create(google).close();

            // an authenticator config with a secret, as the reCAPTCHA of the registration form holds
            created.flows().copy("registration", Map.of("newName", "registration with captcha"));
            String form = "registration with captcha registration form";
            int configured = 0;
            for (String provider : List.of("registration-recaptcha-action", "registration-recaptcha-enterprise")) {
                try {
                    created.flows().addExecution(form, Map.of("provider", provider));
                } catch (RuntimeException unknownProvider) {
                    // the other provider of the version is used instead
                    continue;
                }
                String executionId = created.flows().getExecutions(form).stream()
                        .filter(execution -> provider.equals(execution.getProviderId()))
                        .findFirst()
                        .orElseThrow()
                        .getId();
                AuthenticatorConfigRepresentation config = new AuthenticatorConfigRepresentation();
                config.setAlias(provider.replace("registration-recaptcha", "captcha"));
                config.setConfig(Map.of(
                        "site.key",
                        "planted-site-key",
                        "secret",
                        CAPTCHA_SECRET,
                        "api.key",
                        CAPTCHA_API_KEY,
                        "project.id",
                        "planted-project"));
                created.flows().newExecutionConfig(executionId, config).close();
                configured++;
            }
            assertThat(configured).as("authenticator configs created").isPositive();
        }
    }

    /** The realm lives in the container shared by the other ITs: it is removed. */
    @AfterAll
    static void removeTheRealm() {
        try (Keycloak admin = admin()) {
            admin.realms().findAll().stream()
                    .filter(realm -> REALM.equals(realm.getRealm()))
                    .forEach(realm -> admin.realm(realm.getRealm()).remove());
        }
    }

    /**
     * The normalized document is the extracted one, without the realm attributes equal to the reference realm and
     * without the default protocol of the clients, which {@code realm extract} writes but a diff would list for every
     * realm the extraction did not write.
     */
    @Test
    void theNormalizedDocumentIsTheExtractedOneWithoutTheReferenceDefaults() throws Exception {
        try (Connection connection = connect()) {
            String version = connection.keycloakVersion();
            ObjectNode extracted =
                    (ObjectNode) JSON.readTree(connection.extract(REALM, false).document());
            RealmSnapshot snapshot = connection.snapshot(REALM);
            JsonNode normalized = JSON.readTree(snapshot.normalized());
            Map<String, String> reference = baselines()
                    .getRealm(RealmExtraction.referenceVersion(version, baselines()), REALM)
                    .getAttributes();

            assertThat(extracted.path("attributes").path("cibaInterval").isMissingNode())
                    .as("the extraction writes the default attributes")
                    .isFalse();
            assertThat(normalized.path("attributes").path("cibaInterval").isMissingNode())
                    .isTrue();
            RealmExtraction.withoutReferenceDefaults(
                    extracted,
                    reference,
                    RealmExtraction.scopeProtocols(JSON.readTree(snapshot.raw()).get("clientScopes")));
            assertThat(normalized).isEqualTo(extracted);
        }
    }

    private static BaselineProvider baselines() {
        return new BaselineProvider(JSON, new NormalizationOptions(null, null));
    }

    @Test
    void theRawDocumentKeepsDefaults() throws Exception {
        RealmSnapshot snapshot = snapshot();
        JsonNode raw = JSON.readTree(snapshot.raw());

        JsonNode rawShop = client(raw, "shop");
        JsonNode normalizedShop = client(JSON.readTree(snapshot.normalized()), "shop");
        assertThat(rawShop.has("publicClient")).isTrue();
        assertThat(rawShop.path("publicClient").asBoolean(true)).isFalse();
        // what Keycloak sets by default is in the raw document only
        assertThat(rawShop.path("enabled").asBoolean(false)).isTrue();
        assertThat(rawShop.path("standardFlowEnabled").asBoolean(false)).isTrue();
        assertThat(normalizedShop.has("enabled")).isFalse();
        assertThat(normalizedShop.has("standardFlowEnabled")).isFalse();
        assertThat(raw.path("realm").asText()).isEqualTo(REALM);
        assertThat(raw.has("users")).isFalse();
        assertThat(raw.has("id")).isFalse();
    }

    @Test
    void noSecretInEitherDocument() throws Exception {
        RealmSnapshot snapshot = snapshot();

        for (String document : List.of(snapshot.raw(), snapshot.normalized())) {
            assertThat(document)
                    .doesNotContain(SHOP_SECRET, GOOGLE_SECRET, SMTP_PASSWORD, CAPTCHA_SECRET, CAPTCHA_API_KEY, MASK)
                    .doesNotContain(SIGNING_KEY, ENCRYPTION_KEY);
            JsonNode root = JSON.readTree(document);
            assertThat(client(root, "shop").path("secret").asText()).isEqualTo("{{shopSecret}}");
            assertThat(root.path("smtpServer").path("password").asText()).isEqualTo("{{smtpPassword}}");
            assertThat(client(root, "https://saml.example.org")
                            .path("attributes")
                            .path("saml.signing.private.key")
                            .asText())
                    .isEqualTo("{{httpsSamlExampleOrgSigningPrivateKey}}");
        }
        assertThat(snapshot.toString()).doesNotContain("{{shopSecret}}").doesNotContain("shop");
    }

    @Test
    void theAuthenticatorConfigSecretsArePlaceholdersInBothDocuments() throws Exception {
        RealmSnapshot snapshot = snapshot();

        for (String document : List.of(snapshot.raw(), snapshot.normalized())) {
            JsonNode configs = JSON.readTree(document).path("authenticatorConfig");
            assertThat(configs.isArray() && !configs.isEmpty()).isTrue();
            JsonNode captcha = null;
            for (JsonNode config : configs) {
                if (config.path("alias").asText().startsWith("captcha")) {
                    captcha = config.path("config");
                }
            }
            assertThat(captcha)
                    .as("captcha config in " + configs.size() + " configs")
                    .isNotNull();
            assertThat(captcha.path("secret").asText()).startsWith("{{captcha").endsWith("Secret}}");
            assertThat(captcha.path("api.key").asText()).startsWith("{{captcha").endsWith("ApiKey}}");
            assertThat(captcha.path("site.key").asText()).isEqualTo("planted-site-key");
        }
    }

    @Test
    void theRawDocumentHasNoGeneratedIdentifier() throws Exception {
        JsonNode raw = JSON.readTree(snapshot().raw());

        assertThat(raw.findValues("id")).isEmpty();
        assertThat(raw.findValues("containerId")).isEmpty();
        assertThat(raw.findValues("internalId")).isEmpty();
        raw.path("attributes")
                .fieldNames()
                .forEachRemaining(name -> assertThat(name).doesNotStartWith("io.github.doriangrelu.keycloak.config."));
        assertThat(raw.path("attributes").isEmpty()).isFalse();
    }

    @Test
    void aBlockOfTheRawDocumentEqualsTheNormalizedOneWhenNothingDiffers() throws Exception {
        RealmSnapshot snapshot = snapshot();
        JsonNode raw = JSON.readTree(snapshot.raw());
        JsonNode normalized = JSON.readTree(snapshot.normalized());

        JsonNode rawProvider = raw.path("identityProviders").get(0);
        JsonNode normalizedProvider = normalized.path("identityProviders").get(0);
        assertThat(rawProvider.path("config")).isEqualTo(normalizedProvider.path("config"));
        JsonNode rawMappers = client(raw, "shop").path("protocolMappers");
        JsonNode normalizedMappers = client(normalized, "shop").path("protocolMappers");
        assertThat(normalizedMappers.isArray() && !normalizedMappers.isEmpty()).isTrue();
        assertThat(rawMappers).isEqualTo(normalizedMappers);
        assertThat(raw.path("attributes").path("frontendUrl").asText()).isEqualTo("https://sso.example.org");
    }

    @Test
    void anUnknownRealmFailsWithCode4() {
        try (Connection connection = connect()) {
            Throwable failure = catchThrowable(() -> connection.snapshot("no-such-realm"));

            assertThat(failure)
                    .isInstanceOf(RealmNotFoundOnTargetException.class)
                    .hasMessage(
                            "Realm 'no-such-realm' not found on local: check the 'realm' key of the files, or run 'realm import' to create it");
            assertThat(ExitCodeResolver.resolve(failure).code()).isEqualTo(4);
        }
    }

    private static RealmSnapshot snapshot() {
        try (Connection connection = connect()) {
            return connection.snapshot(REALM);
        }
    }

    private static JsonNode client(final JsonNode document, final String clientId) {
        for (JsonNode client : document.path("clients")) {
            if (clientId.equals(client.path("clientId").asText())) {
                return client;
            }
        }
        throw new AssertionError("No client " + clientId);
    }

    private static Connection connect() {
        return new ChildContextKeycloakConnector(mainEnvironment, ShellAdaptersConfiguration.defaultImportOptions())
                .connect(passwordTarget(), ADMIN_PASSWORD);
    }

    private static Target passwordTarget() {
        return new Target(
                "local",
                URL,
                "master",
                "admin-cli",
                GrantType.PASSWORD,
                Optional.of(ADMIN),
                true,
                Duration.ofSeconds(5));
    }

    private static Keycloak admin() {
        return KeycloakBuilder.builder()
                .serverUrl(URL)
                .realm("master")
                .clientId("admin-cli")
                .username(ADMIN)
                .password(ADMIN_PASSWORD)
                .build();
    }

    /** A private key, encoded as Keycloak keeps the keys of a SAML client. */
    private static String privateKey() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return Base64.getEncoder()
                    .encodeToString(generator.generateKeyPair().getPrivate().getEncoded());
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
