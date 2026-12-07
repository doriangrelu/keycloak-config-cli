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

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.doriangrelu.keycloak.config.application.definition.ClientSecrets;
import io.github.doriangrelu.keycloak.config.application.definition.ExtractedRealm;
import io.github.doriangrelu.keycloak.config.application.definition.RealmNotFoundOnTargetException;
import io.github.doriangrelu.keycloak.config.application.definition.RealmSnapshot;
import io.github.doriangrelu.keycloak.config.domain.definition.SecretKeyNames;
import io.github.doriangrelu.keycloak.config.domain.definition.SecretVariableNames;
import io.github.doriangrelu.keycloak.config.domain.definition.Target;
import io.github.doriangrelu.keycloak.config.domain.user.model.User;
import io.github.doriangrelu.keycloak.config.infrastructure.keycloak.client.ClientKeycloakMapper;
import io.github.doriangrelu.keycloak.config.infrastructure.keycloak.importation.ReconciliationConfiguration;
import io.github.doriangrelu.keycloak.config.infrastructure.keycloak.normalization.BaselineProvider;
import io.github.doriangrelu.keycloak.config.infrastructure.keycloak.normalization.RealmExportNormalizer;
import jakarta.ws.rs.WebApplicationException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.resource.RealmResource;
import org.keycloak.admin.client.resource.UserResource;
import org.keycloak.common.util.MultivaluedHashMap;
import org.keycloak.representations.idm.AuthenticatorConfigRepresentation;
import org.keycloak.representations.idm.ClientMappingsRepresentation;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.ComponentExportRepresentation;
import org.keycloak.representations.idm.GroupRepresentation;
import org.keycloak.representations.idm.IdentityProviderRepresentation;
import org.keycloak.representations.idm.MappingsRepresentation;
import org.keycloak.representations.idm.RealmRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;
import org.keycloak.representations.idm.UserRepresentation;
import org.keycloak.representations.userprofile.config.UPConfig;

/**
 * Reads a realm of a target as an import document (ADR-010): the partial export of the admin API, groups, roles and
 * clients included, its secrets replaced by placeholders, normalized against the reference realm of the version of the
 * target, then the users when asked.
 *
 * <p>No secret value ever reaches the document: the partial export masks them, the masks are replaced by placeholders
 * ({@code {{shopSecret}}}), and any other masked value left is removed. Only {@link #clientSecrets} reads secret values,
 * which it gives in a map that never shows them.
 */
final class RealmExtraction {

    /** The value Keycloak gives a secret in a partial export. */
    static final String MASK = "**********";

    private static final String VAULT = "${vault.";

    private static final boolean EXTRACTION = true;
    private static final boolean SNAPSHOT = false;
    private static final String CLIENT_SECRET = "clientSecret";
    private static final String SMTP_PASSWORD = "password";
    private static final String BIND_CREDENTIAL = "bindCredential";

    private static final int USER_PAGE = 100;

    /** Attributes of a client that hold a secret the import does not need: never written. */
    private static final Set<String> SECRET_CLIENT_ATTRIBUTES = Set.of("client.secret.rotated");

    /** The attributes of a client that hold a private key, by what the key is for. */
    private static final Map<String, String> PRIVATE_KEY_ATTRIBUTES =
            Map.of("saml.signing.private.key", "signing", "saml.encryption.private.key", "encryption");

    /** The realm attribute that makes the import manage the user profile. */
    private static final String USER_PROFILE_ENABLED = "userProfileEnabled";

    /** The keys of a realm that declare a type of resource: an empty one would declare the type, and clean it up. */
    private static final Set<String> TYPES = Set.of(
            "clients",
            "roles",
            "groups",
            "users",
            "identityProviders",
            "identityProviderMappers",
            "authenticationFlows",
            "authenticatorConfig",
            "components",
            "clientScopes",
            "requiredActions",
            "scopeMappings",
            "clientScopeMappings",
            "clientProfiles",
            "clientPolicies",
            "defaultGroups");

    private final Target target;
    private final String keycloakVersion;
    private final Keycloak keycloak;
    private final RealmExportNormalizer normalizer;
    private final ClientKeycloakMapper clientMapper;
    private final BaselineProvider baselines;
    private final ObjectMapper json;

    RealmExtraction(
            final Target target,
            final String keycloakVersion,
            final Keycloak keycloak,
            final RealmExportNormalizer normalizer,
            final ClientKeycloakMapper clientMapper,
            final BaselineProvider baselines) {
        this.target = Objects.requireNonNull(target, "target");
        this.baselines = Objects.requireNonNull(baselines, "baselines");
        this.keycloakVersion = referenceVersion(keycloakVersion, baselines);
        this.keycloak = Objects.requireNonNull(keycloak, "keycloak");
        this.normalizer = Objects.requireNonNull(normalizer, "normalizer");
        this.clientMapper = Objects.requireNonNull(clientMapper, "clientMapper");
        this.json = new ObjectMapper()
                .setSerializationInclusion(JsonInclude.Include.NON_NULL)
                .enable(SerializationFeature.INDENT_OUTPUT);
    }

    ExtractedRealm extract(final String realm, final boolean withUsers) {
        Prepared prepared = prepare(realm, EXTRACTION);
        return normalizedOf(prepared, realm, withUsers);
    }

    /**
     * The realm as two documents from one partial export, its secrets replaced by the same placeholders as
     * {@link #extract}: the normalized document, identical to the one of {@code extract(realm, false)}, and the raw
     * one, not normalized (Keycloak's defaults stay), without users.
     */
    RealmSnapshot snapshot(final String realm) {
        Prepared prepared = prepare(realm, SNAPSHOT);
        // the raw document is read first: it must not see what the normalization does to the export
        String rawDocument = rawOf(prepared, realm);
        String extracted = normalizedOf(prepared, realm, false).document();
        ObjectNode normalized;
        JsonNode raw;
        try {
            raw = this.json.readTree(rawDocument).get("clientScopes");
            normalized = (ObjectNode) this.json.readTree(extracted);
        } catch (JsonProcessingException e) {
            // the document was just written by this class
            throw new IllegalStateException("The normalized document of '" + realm + "' cannot be read back");
        }
        Map<String, String> reference =
                this.baselines.getRealm(this.keycloakVersion, realm).getAttributes();
        withoutReferenceDefaults(normalized, reference == null ? Map.of() : reference, scopeProtocols(raw));
        return new RealmSnapshot(write(normalized), rawDocument);
    }

    /** The partial export of the realm, its secrets replaced by placeholders. */
    private Prepared prepare(final String realm, final boolean forExtraction) {
        RealmResource resource = existing(realm, forExtraction);
        RealmRepresentation exported = resource.partialExport(true, true);
        Set<String> variables = new HashSet<>();
        confidentialClients(realm, exported.getClients(), variables)
                .forEach((name, client) -> client.setSecret(placeholder(name)));
        clientPrivateKeys(
                exported.getClients(),
                client -> this.clientMapper.toClient(client).isOwnedByKeycloak(realm),
                variables);
        List<String> secretWarnings = new ArrayList<>();
        withoutClientSecretAttributes(exported.getClients(), secretWarnings);
        identityProviderSecrets(exported.getIdentityProviders(), variables);
        smtpSecrets(exported, variables);
        bindCredentials(exported.getComponents(), variables);
        authenticatorConfigSecrets(authenticatorConfigsOf(exported), variables);
        // the user profile is read once, for the two documents
        UPConfig[] profile = new UPConfig[1];
        Supplier<JsonNode> written = () -> {
            if (profile[0] == null) {
                profile[0] = resource.users().userProfile().getConfiguration();
            }
            return this.json.valueToTree(profile[0]);
        };
        return new Prepared(resource, exported, variables, secretWarnings, written);
    }

    /** The export as it is, defaults included, in the serialization of the extracted document. */
    private String rawOf(final Prepared prepared, final String realm) {
        ObjectNode document = this.json.valueToTree(prepared.exported());
        // before the identifiers go: the overrides of the clients name their flows by identifier
        withFlowAliases(document);
        withoutGeneratedIdentifiers(document);
        removeObsoleteAttributes(document);
        document.set("userProfile", prepared.profile().get());
        withoutMaskedValues(document, realm);
        return write(document);
    }

    /** The protocol a client has when none is written. */
    private static final String DEFAULT_PROTOCOL = "openid-connect";

    /**
     * The normalized document as {@code diff} reads it: the attributes of the realm equal to the reference realm, and
     * the protocol of a client when it is the default one, are left out. {@code realm extract} writes them, the
     * attributes being replaced whole by the import; a diff would list them for every realm not written by it.
     *
     * @param reference the attributes of the reference realm of the version of the target
     */
    static void withoutReferenceDefaults(final ObjectNode document, final Map<String, String> reference) {
        withoutReferenceDefaults(document, reference, scopeProtocols(document.get("clientScopes")));
    }

    /**
     * {@link #withoutReferenceDefaults(ObjectNode, Map)} with the protocols of the client scopes read elsewhere: the
     * normalized document leaves out the scopes Keycloak creates, the raw export lists them all.
     *
     * @param protocols the protocol of each client scope of the realm, by name; null when unknown
     */
    static void withoutReferenceDefaults(
            final ObjectNode document, final Map<String, String> reference, final Map<String, String> protocols) {
        if (document.get("attributes") instanceof ObjectNode attributes) {
            List<String> defaults = new ArrayList<>();
            attributes.fields().forEachRemaining(field -> {
                String value = reference.get(field.getKey());
                if (value != null
                        && field.getValue().isValueNode()
                        && value.equals(field.getValue().asText())) {
                    defaults.add(field.getKey());
                }
            });
            attributes.remove(defaults);
            if (attributes.isEmpty()) {
                document.remove("attributes");
            }
        }
        if (document.get("clients") instanceof ArrayNode clients) {
            clients.forEach(client -> {
                if (!(client instanceof ObjectNode object)) {
                    return;
                }
                if (DEFAULT_PROTOCOL.equals(object.path("protocol").asText(null))) {
                    object.remove("protocol");
                }
                withoutRealmScopes(
                        object, "defaultClientScopes", document.get("defaultDefaultClientScopes"), protocols);
                withoutRealmScopes(
                        object, "optionalClientScopes", document.get("defaultOptionalClientScopes"), protocols);
            });
        }
    }

    /** The protocol of each client scope of the realm, by name; null when the document lists no client scope. */
    static Map<String, String> scopeProtocols(final JsonNode clientScopes) {
        if (!(clientScopes instanceof ArrayNode scopes)) {
            return null;
        }
        Map<String, String> protocols = new HashMap<>();
        scopes.forEach(scope -> {
            if (scope.hasNonNull("name")) {
                protocols.put(scope.get("name").asText(), scope.path("protocol").asText(DEFAULT_PROTOCOL));
            }
        });
        return protocols;
    }

    /**
     * Leaves out the scopes a client has when they are the default scopes the realm writes for the protocol of the
     * client: Keycloak gives them to every client created without scopes, so a client of a hardened realm does not
     * differ from its files for them. A scope without protocol is an OpenID Connect one.
     *
     * @param protocols the protocol of each client scope of the realm, null when unknown (every realm scope counts)
     */
    private static void withoutRealmScopes(
            final ObjectNode client,
            final String key,
            final JsonNode realmScopes,
            final Map<String, String> protocols) {
        if (client.get(key) instanceof ArrayNode scopes && realmScopes instanceof ArrayNode defaults) {
            String protocol = client.path("protocol").asText(DEFAULT_PROTOCOL);
            Set<String> own = new HashSet<>();
            scopes.forEach(scope -> own.add(scope.asText()));
            Set<String> fromRealm = new HashSet<>();
            defaults.forEach(scope -> {
                String name = scope.asText();
                if (protocols == null || protocol.equals(protocols.getOrDefault(name, DEFAULT_PROTOCOL))) {
                    fromRealm.add(name);
                }
            });
            if (own.equals(fromRealm)) {
                client.remove(key);
            }
        }
    }

    /**
     * The flows a client uses instead of the flows of its realm ({@code authenticationFlowBindingOverrides}), named by
     * their alias, as the normalized document and the files name them, in place of their generated identifier. An
     * identifier of no flow of the realm is kept.
     */
    static void withFlowAliases(final ObjectNode document) {
        Map<String, String> aliases = new HashMap<>();
        if (document.get("authenticationFlows") instanceof ArrayNode flows) {
            flows.forEach(flow -> {
                if (flow.hasNonNull("id") && flow.hasNonNull("alias")) {
                    aliases.put(flow.get("id").asText(), flow.get("alias").asText());
                }
            });
        }
        if (!(document.get("clients") instanceof ArrayNode clients)) {
            return;
        }
        clients.forEach(client -> {
            if (client.get("authenticationFlowBindingOverrides") instanceof ObjectNode overrides) {
                List<String> bindings = new ArrayList<>();
                overrides.fieldNames().forEachRemaining(bindings::add);
                for (String binding : bindings) {
                    String flow = overrides.get(binding).asText();
                    overrides.put(binding, aliases.getOrDefault(flow, flow));
                }
            }
        });
    }

    /** The identifiers Keycloak generates: the files never carry them, and the import never reads them. */
    private static final Set<String> GENERATED_IDENTIFIERS = Set.of("id", "_id", "containerId", "internalId");

    /** The keys whose content is free-form, where a key named like an identifier is data. */
    private static final Set<String> FREE_FORM = Set.of("config", "attributes", "smtpServer", "access");

    private static void withoutGeneratedIdentifiers(final JsonNode node) {
        if (node instanceof ObjectNode object) {
            GENERATED_IDENTIFIERS.forEach(object::remove);
            object.fields().forEachRemaining(field -> {
                if (!FREE_FORM.contains(field.getKey())) {
                    withoutGeneratedIdentifiers(field.getValue());
                }
            });
        } else if (node instanceof ArrayNode array) {
            array.forEach(RealmExtraction::withoutGeneratedIdentifiers);
        }
    }

    /** The obsolete attributes of former versions, which the import removes: not part of the realm. */
    private static void removeObsoleteAttributes(final ObjectNode document) {
        if (document.get("attributes") instanceof ObjectNode attributes) {
            List<String> obsolete = new ArrayList<>();
            attributes.fieldNames().forEachRemaining(name -> {
                if (name.startsWith(ReconciliationConfiguration.OBSOLETE_ATTRIBUTE_PREFIX)) {
                    obsolete.add(name);
                }
            });
            attributes.remove(obsolete);
        }
    }

    private ExtractedRealm normalizedOf(final Prepared prepared, final String realm, final boolean withUsers) {
        RealmResource resource = prepared.resource();
        RealmRepresentation exported = prepared.exported();
        Set<String> variables = prepared.variables();
        List<String> secretWarnings = prepared.secretWarnings();
        RealmExportNormalizer.Normalized normalized = this.normalizer.normalize(exported, this.keycloakVersion);
        ObjectNode document = this.json.valueToTree(normalized.realm());
        document.remove("id");
        boolean customProfile = userProfile(prepared.profile().get(), document);
        ObjectNode attributes = attributesOf(exported.getAttributes(), customProfile);
        document.remove("attributes");
        if (attributes != null) {
            document.set("attributes", attributes);
        }
        int skippedUsers = 0;
        if (withUsers) {
            Users users = users(resource, realm);
            document.set("users", users.extracted());
            skippedUsers = users.skipped();
        }
        withoutEmptyTypes(document);
        List<String> warnings = new ArrayList<>(secretWarnings);
        normalized
                .missing()
                .forEach(missing -> warnings.add("Default "
                        + missing.type().label().toLowerCase(Locale.ROOT) + " '" + missing.key()
                        + "' was deleted in Keycloak: an import may bring it back"));
        warnings.addAll(withoutMaskedValues(document, realm));
        return new ExtractedRealm(realm, write(document), List.copyOf(variables), warnings, skippedUsers);
    }

    ClientSecrets clientSecrets(final String realm) {
        RealmResource resource = existing(realm, EXTRACTION);
        RealmRepresentation exported = resource.partialExport(false, true);
        Map<String, String> secrets = new LinkedHashMap<>();
        confidentialClients(realm, exported.getClients(), new HashSet<>())
                .forEach((name, client) -> secrets.put(
                        name, resource.clients().get(client.getId()).getSecret().getValue()));
        return ClientSecrets.of(secrets);
    }

    /** The version whose reference realm is used: the one of the target, else the latest known one. */
    static String referenceVersion(final String keycloakVersion, final BaselineProvider baselines) {
        return keycloakVersion == null || keycloakVersion.isBlank() ? baselines.latestVersion() : keycloakVersion;
    }

    /**
     * The user profile, when it is not the one Keycloak gives a new realm (the reference of the version of the target;
     * always written when that reference has none).
     *
     * @return whether the profile was written
     */
    private boolean userProfile(final JsonNode written, final ObjectNode document) {
        boolean byDefault = this.baselines
                .getUserProfile(this.keycloakVersion)
                .map(reference -> this.json.valueToTree(reference).equals(written))
                .orElse(false);
        if (!byDefault) {
            document.set("userProfile", written);
        }
        return !byDefault;
    }

    /**
     * The attributes of the realm, written whole since declared attributes replace the current ones (the normalization
     * would keep only the ones that differ from the reference realm), sorted, without the obsolete attributes of former
     * versions, which the import removes; with {@code userProfileEnabled}, which makes the import manage a written user
     * profile. {@code null} when there is none.
     */
    static ObjectNode attributesOf(final Map<String, String> exported, final boolean userProfile) {
        ObjectNode attributes = new ObjectMapper().createObjectNode();
        if (exported != null) {
            new TreeMap<>(exported).forEach((name, value) -> {
                if (value != null && !name.startsWith(ReconciliationConfiguration.OBSOLETE_ATTRIBUTE_PREFIX)) {
                    attributes.put(name, value);
                }
            });
        }
        if (userProfile) {
            attributes.put(USER_PROFILE_ENABLED, "true");
        }
        return attributes.isEmpty() ? null : attributes;
    }

    /** The realm, once checked that the target has it; the hint of the error depends on who asks. */
    private RealmResource existing(final String realm, final boolean forExtraction) {
        RealmResource resource = this.keycloak.realm(realm);
        try {
            resource.toRepresentation();
        } catch (WebApplicationException failure) {
            if (failure.getResponse() != null && failure.getResponse().getStatus() == 404) {
                throw forExtraction
                        ? RealmNotFoundOnTargetException.duringExtraction(realm, this.target)
                        : new RealmNotFoundOnTargetException(realm, this.target);
            }
            throw failure;
        }
        return resource;
    }

    /**
     * The clients whose secret becomes a variable, by the name of the variable, sorted by client id: the confidential
     * clients that are not Keycloak's. The secret of the others is left out: Keycloak owns the secret of its clients,
     * and a public client has none. The clients are named first, so that {@link #clientSecrets} gives the same names.
     */
    private Map<String, ClientRepresentation> confidentialClients(
            final String realm, final List<ClientRepresentation> clients, final Set<String> taken) {
        Map<String, ClientRepresentation> confidential = new LinkedHashMap<>();
        if (clients == null) {
            return confidential;
        }
        List<ClientRepresentation> sorted = clients.stream()
                .filter(client -> client.getClientId() != null)
                .sorted(Comparator.comparing(ClientRepresentation::getClientId))
                .toList();
        for (ClientRepresentation client : sorted) {
            if (!isSecret(client.getSecret())) {
                continue;
            }
            if (Boolean.TRUE.equals(client.isPublicClient())
                    || this.clientMapper.toClient(client).isOwnedByKeycloak(realm)) {
                client.setSecret(null);
                continue;
            }
            String name = SecretVariableNames.unique(SecretVariableNames.client(client.getClientId()), taken);
            taken.add(name);
            confidential.put(name, client);
        }
        return confidential;
    }

    /**
     * The secrets of the identity providers, sorted by alias: the client secret, then every other entry of the
     * configuration Keycloak hides, sorted. The import replaces the configuration whole: none may be left out.
     */
    static void identityProviderSecrets(final List<IdentityProviderRepresentation> providers, final Set<String> taken) {
        if (providers == null) {
            return;
        }
        providers.stream()
                .filter(provider -> provider.getAlias() != null && provider.getConfig() != null)
                .sorted(Comparator.comparing(IdentityProviderRepresentation::getAlias))
                .forEach(provider -> {
                    Map<String, String> config = new HashMap<>(provider.getConfig());
                    if (isSecret(config.get(CLIENT_SECRET))) {
                        config.put(
                                CLIENT_SECRET,
                                variable(SecretVariableNames.identityProvider(provider.getAlias()), taken));
                    }
                    new TreeMap<>(config).forEach((key, value) -> {
                        if (isHiddenOrSecret(key, value) && !isPlaceholder(value)) {
                            config.put(
                                    key,
                                    variable(SecretVariableNames.identityProvider(provider.getAlias(), key), taken));
                        }
                    });
                    provider.setConfig(config);
                });
    }

    /**
     * The secrets of the SMTP server: the password, then every other entry Keycloak hides, sorted. The import replaces
     * the SMTP server whole: none may be left out.
     */
    static void smtpSecrets(final RealmRepresentation exported, final Set<String> taken) {
        Map<String, String> smtp = exported.getSmtpServer();
        if (smtp == null) {
            return;
        }
        Map<String, String> withPlaceholders = new HashMap<>(smtp);
        if (isSecret(smtp.get(SMTP_PASSWORD))) {
            withPlaceholders.put(SMTP_PASSWORD, variable(SecretVariableNames.smtpPassword(), taken));
        }
        new TreeMap<>(withPlaceholders).forEach((key, value) -> {
            if (isHiddenOrSecret(key, value) && !isPlaceholder(value)) {
                withPlaceholders.put(key, variable(SecretVariableNames.smtp(key), taken));
            }
        });
        exported.setSmtpServer(withPlaceholders);
    }

    /**
     * The private keys of the clients (SAML signing and encryption keys), which Keycloak exports in clear: each one
     * becomes a variable, sorted by client id. The keys of a client Keycloak owns are left out.
     */
    static void clientPrivateKeys(
            final List<ClientRepresentation> clients,
            final Predicate<ClientRepresentation> ownedByKeycloak,
            final Set<String> taken) {
        if (clients == null) {
            return;
        }
        clients.stream()
                .filter(client -> client.getClientId() != null && client.getAttributes() != null)
                .sorted(Comparator.comparing(ClientRepresentation::getClientId))
                .forEach(client -> {
                    Map<String, String> attributes = new HashMap<>(client.getAttributes());
                    new TreeMap<>(PRIVATE_KEY_ATTRIBUTES).forEach((attribute, use) -> {
                        String value = attributes.get(attribute);
                        if (value == null || value.isBlank() || value.startsWith(VAULT)) {
                            return;
                        }
                        if (ownedByKeycloak.test(client)) {
                            attributes.remove(attribute);
                        } else {
                            attributes.put(
                                    attribute,
                                    variable(SecretVariableNames.clientPrivateKey(client.getClientId(), use), taken));
                        }
                    });
                    client.setAttributes(attributes);
                });
    }

    /**
     * The secrets of the authenticator configs (reCAPTCHA...), which Keycloak exports in clear, sorted by alias: every
     * entry Keycloak hides or whose name tells a secret. The import replaces a configuration whole: none may be left
     * out.
     */
    static void authenticatorConfigSecrets(
            final List<AuthenticatorConfigRepresentation> configs, final Set<String> taken) {
        if (configs == null) {
            return;
        }
        configs.stream()
                .filter(config -> config.getAlias() != null && config.getConfig() != null)
                .sorted(Comparator.comparing(AuthenticatorConfigRepresentation::getAlias))
                .forEach(config -> {
                    Map<String, String> entries = new HashMap<>(config.getConfig());
                    new TreeMap<>(entries).forEach((key, value) -> {
                        if (isHiddenOrSecret(key, value)) {
                            entries.put(
                                    key,
                                    variable(SecretVariableNames.authenticatorConfig(config.getAlias(), key), taken));
                        }
                    });
                    config.setConfig(entries);
                });
    }

    @SuppressWarnings("deprecation") // the authenticator configs of an export
    private static List<AuthenticatorConfigRepresentation> authenticatorConfigsOf(final RealmRepresentation exported) {
        return exported.getAuthenticatorConfig();
    }

    /**
     * The attributes of the clients that hold a secret the import does not need ({@code client.secret.rotated}): left
     * out, with a warning that names them. The import keeps the attributes a file does not declare.
     */
    static void withoutClientSecretAttributes(final List<ClientRepresentation> clients, final List<String> warnings) {
        if (clients == null) {
            return;
        }
        clients.stream()
                .filter(client -> client.getAttributes() != null)
                .sorted(Comparator.comparing(client -> String.valueOf(client.getClientId())))
                .forEach(client -> {
                    Map<String, String> attributes = new HashMap<>(client.getAttributes());
                    new TreeSet<>(SECRET_CLIENT_ATTRIBUTES).forEach(attribute -> {
                        if (attributes.remove(attribute) != null) {
                            warnings.add("attributes." + attribute + " of client '" + client.getClientId()
                                    + "' is a secret and was not extracted");
                        }
                    });
                    client.setAttributes(attributes);
                });
    }

    /**
     * Whether the name of a configuration entry tells a secret: it ends with secret, password, private key or API key
     * ({@code authTokenClientSecret}, {@code api.key}), unlike a setting about one
     * ({@code require.password.update.after.registration}).
     */
    static boolean isSecretKey(final String key) {
        return SecretKeyNames.isSecretKey(key);
    }

    /** A value Keycloak hides, or a secret value under a name that tells a secret. */
    private static boolean isHiddenOrSecret(final String key, final String value) {
        return MASK.equals(value) || (isSecretKey(key) && isSecret(value));
    }

    private static boolean isPlaceholder(final String value) {
        return value != null && value.startsWith("{{") && value.endsWith("}}");
    }

    /** A placeholder for a new variable, its name made unique and taken. */
    private static String variable(final String name, final Set<String> taken) {
        String unique = SecretVariableNames.unique(name, taken);
        taken.add(unique);
        return placeholder(unique);
    }

    /** The bind credentials of the components (LDAP), sub-components included, sorted by component name. */
    private static void bindCredentials(
            final MultivaluedHashMap<String, ComponentExportRepresentation> components, final Set<String> taken) {
        List<ComponentExportRepresentation> all = new ArrayList<>();
        collect(components, all);
        all.stream()
                .filter(component -> component.getName() != null && component.getConfig() != null)
                .filter(component -> isSecret(component.getConfig().getFirst(BIND_CREDENTIAL)))
                .sorted(Comparator.comparing(ComponentExportRepresentation::getName))
                .forEach(component -> {
                    String name = SecretVariableNames.unique(SecretVariableNames.component(component.getName()), taken);
                    taken.add(name);
                    component.getConfig().put(BIND_CREDENTIAL, new ArrayList<>(List.of(placeholder(name))));
                });
    }

    private static void collect(
            final MultivaluedHashMap<String, ComponentExportRepresentation> components,
            final List<ComponentExportRepresentation> all) {
        if (components == null) {
            return;
        }
        components.values().stream()
                .filter(Objects::nonNull)
                .flatMap(Collection::stream)
                .forEach(component -> {
                    all.add(component);
                    collect(component.getSubComponents(), all);
                });
    }

    /** A value that holds a secret: neither empty nor a reference to the vault of Keycloak. */
    private static boolean isSecret(final String value) {
        return value != null && !value.isBlank() && !value.startsWith(VAULT);
    }

    private static String placeholder(final String name) {
        return "{{" + name + "}}";
    }

    /**
     * The local users, sorted by username, without id, date nor credentials; their direct role mappings, without the
     * default roles of the realm, and their groups. The users of a directory and the service accounts are skipped.
     */
    private Users users(final RealmResource resource, final String realm) {
        List<UserRepresentation> local = new ArrayList<>();
        int skipped = 0;
        for (int first = 0; ; first += USER_PAGE) {
            List<UserRepresentation> page = resource.users().list(first, USER_PAGE);
            for (UserRepresentation user : page) {
                if (user.getFederationLink() != null || user.getServiceAccountClientId() != null) {
                    skipped++;
                } else {
                    local.add(user);
                }
            }
            if (page.size() < USER_PAGE) {
                break;
            }
        }
        ArrayNode extracted = this.json.createArrayNode();
        local.stream()
                .sorted(Comparator.comparing(UserRepresentation::getUsername))
                .forEach(user -> extracted.add(userOf(resource.users().get(user.getId()), user, realm)));
        return new Users(extracted, skipped);
    }

    private ObjectNode userOf(final UserResource resource, final UserRepresentation user, final String realm) {
        ObjectNode node = this.json.createObjectNode();
        node.put("username", user.getUsername());
        putIfSet(node, "enabled", user.isEnabled());
        putIfSet(node, "email", user.getEmail());
        putIfSet(node, "emailVerified", user.isEmailVerified());
        putIfSet(node, "firstName", user.getFirstName());
        putIfSet(node, "lastName", user.getLastName());
        if (user.getAttributes() != null && !user.getAttributes().isEmpty()) {
            node.set("attributes", this.json.valueToTree(new TreeMap<>(user.getAttributes())));
        }
        putSorted(node, "requiredActions", user.getRequiredActions());

        MappingsRepresentation mappings = resource.roles().getAll();
        String defaultRoles = User.defaultRolesOf(realm);
        if (mappings.getRealmMappings() != null) {
            putSorted(
                    node,
                    "realmRoles",
                    mappings.getRealmMappings().stream()
                            .map(RoleRepresentation::getName)
                            .filter(name -> !defaultRoles.equals(name))
                            .toList());
        }
        if (mappings.getClientMappings() != null) {
            Map<String, List<String>> clientRoles = new TreeMap<>();
            for (ClientMappingsRepresentation client :
                    mappings.getClientMappings().values()) {
                if (client.getMappings() != null && !client.getMappings().isEmpty()) {
                    clientRoles.put(
                            client.getClient(),
                            client.getMappings().stream()
                                    .map(RoleRepresentation::getName)
                                    .sorted()
                                    .toList());
                }
            }
            if (!clientRoles.isEmpty()) {
                node.set("clientRoles", this.json.valueToTree(clientRoles));
            }
        }
        putSorted(
                node,
                "groups",
                resource.groups(0, Integer.MAX_VALUE).stream()
                        .map(GroupRepresentation::getPath)
                        .toList());
        return node;
    }

    private void putIfSet(final ObjectNode node, final String field, final Object value) {
        if (value != null) {
            node.set(field, this.json.valueToTree(value));
        }
    }

    private static void putSorted(final ObjectNode node, final String field, final Collection<String> values) {
        if (values != null && !values.isEmpty()) {
            ArrayNode array = node.putArray(field);
            new TreeSet<>(values).forEach(array::add);
        }
    }

    /** The types left empty are removed: the files are the only truth, and a type declared empty would be cleaned. */
    private static void withoutEmptyTypes(final ObjectNode document) {
        if (document.get("roles") instanceof ObjectNode roles) {
            removeIfEmpty(roles, "realm");
            removeIfEmpty(roles, "client");
        }
        TYPES.forEach(type -> removeIfEmpty(document, type));
    }

    private static void removeIfEmpty(final ObjectNode node, final String field) {
        JsonNode value = node.get(field);
        if (value != null && (value.isNull() || (value.isContainerNode() && value.isEmpty()))) {
            node.remove(field);
        }
    }

    /**
     * Any value Keycloak masked and no placeholder replaced: the field is left out, with a warning that names it and
     * its element, never its value.
     */
    static List<String> withoutMaskedValues(final ObjectNode document, final String realm) {
        List<String> warnings = new ArrayList<>();
        strip(document, "realm '" + realm + "'", "", warnings);
        return warnings;
    }

    private static void strip(
            final JsonNode node, final String element, final String path, final List<String> warnings) {
        if (!(node instanceof ObjectNode object)) {
            return;
        }
        Iterator<Map.Entry<String, JsonNode>> fields = object.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            String name = path.isEmpty() ? field.getKey() : path + "." + field.getKey();
            JsonNode value = field.getValue();
            if (isMasked(value)) {
                fields.remove();
                warnings.add(name + " of " + element + " is hidden by Keycloak and was not extracted");
            } else if (value.isArray()) {
                for (JsonNode item : value) {
                    String itemElement = elementOf(field.getKey(), item);
                    strip(item, itemElement == null ? element : itemElement, itemElement == null ? name : "", warnings);
                }
            } else {
                strip(value, element, name, warnings);
            }
        }
    }

    /** {@code client 'shop'}, {@code component 'ldap'}..., or {@code null} for an item that is no named element. */
    private static String elementOf(final String collection, final JsonNode item) {
        if (!item.isObject()) {
            return null;
        }
        for (String identifier : List.of("clientId", "alias", "name", "username")) {
            if (item.hasNonNull(identifier)) {
                return kindOf(collection) + " '" + item.get(identifier).asText() + "'";
            }
        }
        return null;
    }

    private static String kindOf(final String collection) {
        return switch (collection) {
            case "clients" -> "client";
            case "identityProviders" -> "identity provider";
            case "identityProviderMappers" -> "identity provider mapper";
            case "clientScopes" -> "client scope";
            case "protocolMappers" -> "protocol mapper";
            case "authenticatorConfig" -> "authenticator config";
            case "requiredActions" -> "required action";
            case "groups", "subGroups" -> "group";
            case "users" -> "user";
            default -> collection.contains(".") ? "component" : collection;
        };
    }

    private static boolean isMasked(final JsonNode value) {
        if (value.isTextual()) {
            return MASK.equals(value.asText());
        }
        if (value.isArray()) {
            for (JsonNode element : value) {
                if (element.isTextual() && MASK.equals(element.asText())) {
                    return true;
                }
            }
        }
        return false;
    }

    private String write(final ObjectNode document) {
        try {
            return this.json.writeValueAsString(document);
        } catch (JsonProcessingException failure) {
            // the message of Jackson may quote the document: neither it nor the failure is kept
            throw new IllegalStateException("The extracted realm cannot be written as JSON");
        }
    }

    private record Prepared(
            RealmResource resource,
            RealmRepresentation exported,
            Set<String> variables,
            List<String> secretWarnings,
            Supplier<JsonNode> profile) {}

    private record Users(ArrayNode extracted, int skipped) {}
}
