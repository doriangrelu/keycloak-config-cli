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

package io.github.doriangrelu.keycloak.config.infrastructure.source.rules;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.BuiltIns;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.ElementKeys;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Finding;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyPath;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.KeyValue;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.OrganisationRules;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.RealmContext;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.RuleElement;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.RuleEngine;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.RuleSet;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Severity;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.Verdict;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The hardening rules for clients of the real {@code base-rules.yaml}, with a compliant client and one defect each. */
class BaseClientRulesTest {

    private static final RuleEngine ENGINE = new RuleEngine(
            RuleSet.of(new RuleFilesOnDisk(Optional.empty()).base(), List.of(), OrganisationRules.none()));
    private static final RealmContext CONTEXT = new RealmContext(null, Optional.empty(), BuiltIns.none());
    private static final String PKCE = "attributes.\"pkce.code.challenge.method\"";
    private static final String LIGHTWEIGHT = "attributes.\"client.use.lightweight.access.token.enabled\"";

    @Test
    void aCompliantClientHasNoFinding() {
        assertThat(findings(compliant())).isEmpty();
    }

    @Test
    void implicitFlowIsRefused() {
        assertThat(findings(compliant().with("implicitFlowEnabled", "true")))
                .contains(new Failure("client.implicit-flow.off", Severity.REQUIRED));
    }

    @Test
    void passwordGrantIsRefused() {
        assertThat(findings(compliant().with("directAccessGrantsEnabled", "true")))
                .contains(new Failure("client.password-grant.off", Severity.REQUIRED));
    }

    @Test
    void aWebApplicationWithoutPkceIsAdvised() {
        Client webApplication = compliant().with("publicClient", "false").without(PKCE);

        assertThat(findings(webApplication))
                .containsExactly(new Failure("client.web-application.pkce", Severity.ADVICE));
        assertThat(findings(webApplication.with(PKCE, "S256"))).isEmpty();
    }

    @Test
    void aSinglePageApplicationIsNotConcernedByTheWebApplicationPkceRule() {
        // The spa has its own required rule; the advice of the web application does not apply
        assertThat(findings(compliant().without(PKCE)))
                .containsExactly(new Failure("client.spa.pkce", Severity.REQUIRED));
    }

    @Test
    void aWildcardHostIsRefusedButAPathWildcardIsAllowed() {
        assertThat(failures(compliant().withList("redirectUris", "https://app.example.org/*")))
                .isEmpty();
        assertThat(failures(compliant().withList("redirectUris", "https://*.example.org/*")))
                .contains("client.redirect-uris.no-wildcard-host");
        assertThat(failures(compliant().withList("redirectUris", "https://app.example.org/*", "https://*/cb")))
                .contains("client.redirect-uris.no-wildcard-host");
    }

    @Test
    void redirectUrisMustUseHttps() {
        for (String allowed : List.of(
                "https://app.example.org/*",
                "/*",
                "http://localhost:8080/*",
                "http://localhost/cb",
                "http://127.0.0.1:3000/cb",
                "com.example.app:/callback")) {
            assertThat(failures(compliant().withList("redirectUris", allowed)))
                    .as(allowed)
                    .isEmpty();
        }
        for (String refused : List.of("http://app.example.org/*", "ftp://app.example.org/", "*")) {
            assertThat(failures(compliant().withList("redirectUris", refused)))
                    .as(refused)
                    .contains("client.redirect-uris.https");
        }
        // A value that holds a placeholder is not judged: neither a refusal nor a warning
        Client templated = compliant().withList("redirectUris", "{{appUrl}}/*");
        assertThat(failures(templated)).isEmpty();
        assertThat(verdict(templated).unverifiable())
                .extracting(Finding::ruleId)
                .contains("client.redirect-uris.https", "client.redirect-uris.no-wildcard-host");
    }

    @Test
    void aClientWithoutRedirectUrisIsNotJudgedByTheHttpsRule() {
        // A service or an API has no redirect URI: the rule judges the URIs a client writes
        assertThat(failures(compliant().without("redirectUris"))).isEmpty();
    }

    @Test
    void aWildcardWebOriginIsRefused() {
        assertThat(failures(compliant().withList("webOrigins", "*"))).contains("client.web-origins.no-wildcard");
        assertThat(failures(compliant().withList("webOrigins", "https://a.example.org", "*")))
                .contains("client.web-origins.no-wildcard");
        assertThat(failures(compliant().withList("webOrigins", "+"))).isEmpty();
        assertThat(failures(compliant().without("webOrigins"))).isEmpty();
    }

    @Test
    void aWildcardPostLogoutUriIsRefused() {
        String key = "attributes.\"post.logout.redirect.uris\"";
        for (String refused : List.of("*", "a##*", "*##b")) {
            assertThat(failures(compliant().with(key, refused)))
                    .as(refused)
                    .contains("client.post-logout-redirect-uris.no-wildcard");
        }
        for (String allowed : List.of("https://x/##+", "https://x/*", "+", "https://a/##https://b/*")) {
            assertThat(failures(compliant().with(key, allowed))).as(allowed).isEmpty();
        }
    }

    @Test
    void fullScopeIsAdvised() {
        assertThat(findings(compliant().with("fullScopeAllowed", "true")))
                .containsExactly(new Failure("client.full-scope.off", Severity.ADVICE));
        // Absent, Keycloak applies the full scope: the rule says so
        assertThat(findings(compliant().without("fullScopeAllowed")))
                .containsExactly(new Failure("client.full-scope.off", Severity.ADVICE));
    }

    @Test
    void deviceAndCibaGrantsAreAdvised() {
        assertThat(findings(compliant().with("attributes.\"oauth2.device.authorization.grant.enabled\"", "true")))
                .containsExactly(new Failure("client.device-and-ciba-grants.off", Severity.ADVICE));
        assertThat(findings(compliant().with("attributes.\"oidc.ciba.grant.enabled\"", "true")))
                .containsExactly(new Failure("client.device-and-ciba-grants.off", Severity.ADVICE));
        assertThat(findings(compliant().with("attributes.\"oidc.ciba.grant.enabled\"", "false")))
                .isEmpty();
    }

    @Test
    void theLightweightTokenIsRequired() {
        assertThat(findings(compliant().without(LIGHTWEIGHT)))
                .containsExactly(new Failure("client.lightweight-access-token", Severity.REQUIRED));
        assertThat(failures(compliant().with(LIGHTWEIGHT, "false"))).containsExactly("client.lightweight-access-token");
    }

    @Test
    void offlineAndWebOriginsScopesAreRefused() {
        assertThat(findings(compliant())).isEmpty();
        assertThat(failures(compliant().withList("defaultClientScopes", "profile", "offline_access")))
                .containsExactly("client.scopes.no-offline-or-web-origins");
        assertThat(failures(compliant().withList("optionalClientScopes", "web-origins")))
                .containsExactly("client.scopes.no-offline-or-web-origins");
        assertThat(failures(compliant().withList("defaultClientScopes", "profile", "email")))
                .isEmpty();
    }

    @Test
    void defaultsAtCreation() {
        Map<KeyPath, KeyValue> forSpa = defaults(flows("true", "true"));
        assertThat(text(forSpa, "fullScopeAllowed")).isEqualTo("false");
        assertThat(text(forSpa, LIGHTWEIGHT)).isEqualTo("true");
        assertThat(text(forSpa, PKCE)).isEqualTo("S256");

        Map<KeyPath, KeyValue> forWebApplication = defaults(flows("false", "true"));
        assertThat(text(forWebApplication, "fullScopeAllowed")).isEqualTo("false");
        assertThat(text(forWebApplication, LIGHTWEIGHT)).isEqualTo("true");
        assertThat(text(forWebApplication, PKCE)).isEqualTo("S256");

        // A service has no standard flow: no PKCE
        Map<KeyPath, KeyValue> forService = defaults(flows("false", "false").with("serviceAccountsEnabled", "true"));
        assertThat(text(forService, "fullScopeAllowed")).isEqualTo("false");
        assertThat(text(forService, LIGHTWEIGHT)).isEqualTo("true");
        assertThat(forService).doesNotContainKey(KeyPath.parse(PKCE));
    }

    private static Map<KeyPath, KeyValue> defaults(final Client client) {
        return ENGINE.defaults(RuleElement.CLIENT, client.keys()).values();
    }

    private static String text(final Map<KeyPath, KeyValue> values, final String key) {
        return ((KeyValue.Scalar) values.get(KeyPath.parse(key))).value().raw();
    }

    private static Verdict verdict(final Client client) {
        return ENGINE.check(RuleElement.CLIENT, Optional.empty(), client.keys(), CONTEXT);
    }

    private static List<Failure> findings(final Client client) {
        return ENGINE.report(RuleElement.CLIENT, client.keys(), CONTEXT).stream()
                .map(finding -> new Failure(finding.ruleId(), finding.severity()))
                .toList();
    }

    private static List<String> failures(final Client client) {
        return findings(client).stream().map(Failure::id).toList();
    }

    private static Client flows(final String publicClient, final String standardFlow) {
        return new Client(new LinkedHashMap<>())
                .with("publicClient", publicClient)
                .with("standardFlowEnabled", standardFlow)
                .with("implicitFlowEnabled", "false")
                .with("directAccessGrantsEnabled", "false")
                .with("serviceAccountsEnabled", "false");
    }

    /** A single-page application that meets every rule. */
    private static Client compliant() {
        return flows("true", "true")
                .withList("redirectUris", "https://app.example.org/*")
                .withList("webOrigins", "+")
                .with("fullScopeAllowed", "false")
                .with(PKCE, "S256")
                .with(LIGHTWEIGHT, "true");
    }

    private record Failure(String id, Severity severity) {}

    /** The view of a client by key, as the rules read it. */
    private record Client(Map<String, Object> values) {

        Client with(final String key, final String value) {
            return copy(key, value);
        }

        Client withList(final String key, final String... items) {
            return copy(key, List.of(items));
        }

        Client without(final String key) {
            Map<String, Object> copy = new LinkedHashMap<>(this.values);
            copy.remove(key);
            return new Client(copy);
        }

        private Client copy(final String key, final Object value) {
            Map<String, Object> copy = new LinkedHashMap<>(this.values);
            copy.put(key, value);
            return new Client(copy);
        }

        ElementKeys keys() {
            Map<KeyPath, KeyValue> keys = new LinkedHashMap<>();
            this.values.forEach((key, value) -> keys.put(
                    KeyPath.parse(key),
                    value instanceof List<?> items
                            ? new KeyValue.Listed(items.stream()
                                    .map(item -> TemplatedValue.of(item.toString()))
                                    .toList())
                            : new KeyValue.Scalar(TemplatedValue.of(value.toString()))));
            return new ElementKeys(keys);
        }
    }
}
