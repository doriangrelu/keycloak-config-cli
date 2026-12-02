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

/** The hardening rules for the realm of the real {@code base-rules.yaml}, with a compliant realm and one defect each. */
class BaseRealmRulesTest {

    private static final RuleEngine ENGINE = new RuleEngine(
            RuleSet.of(new RuleFilesOnDisk(Optional.empty()).base(), List.of(), OrganisationRules.none()));
    private static final RealmContext CONTEXT = new RealmContext(null, Optional.empty(), BuiltIns.none());
    private static final String POLICY = "passwordPolicy";
    private static final String DEFAULT_POLICY =
            "length(12) and upperCase(1) and lowerCase(1) and digits(1) and specialChars(1) and notUsername(undefined)"
                    + " and notEmail(undefined) and passwordHistory(3)";

    @Test
    void aCompliantRealmHasNoFinding() {
        assertThat(findings(compliant())).isEmpty();
    }

    @Test
    void sslRequiredNoneIsRefused() {
        assertThat(findings(compliant().with("sslRequired", "none")))
                .containsExactly(new Failure("realm.ssl-required", Severity.REQUIRED));
        assertThat(findings(compliant().with("sslRequired", "external"))).isEmpty();
        assertThat(findings(compliant().with("sslRequired", "all"))).isEmpty();
    }

    @Test
    void bruteForceProtectionIsRequired() {
        assertThat(findings(compliant().with("bruteForceProtected", "false")))
                .containsExactly(new Failure("realm.brute-force", Severity.REQUIRED));
        assertThat(findings(compliant().without("bruteForceProtected")))
                .containsExactly(new Failure("realm.brute-force", Severity.REQUIRED));
    }

    @Test
    void theThresholds() {
        assertThat(findings(compliant().with("failureFactor", "10"))).isEmpty();
        assertThat(findings(compliant().with("failureFactor", "11")))
                .containsExactly(new Failure("realm.brute-force.failure-factor", Severity.ADVICE));
        // Without the brute force protection the failure factor is not judged
        assertThat(failures(compliant().with("bruteForceProtected", "false").with("failureFactor", "30")))
                .containsExactly("realm.brute-force");
        assertThat(findings(compliant().with("accessTokenLifespan", "300"))).isEmpty();
        assertThat(findings(compliant().with("accessTokenLifespan", "301")))
                .containsExactly(new Failure("realm.access-token-lifespan", Severity.ADVICE));
        assertThat(findings(compliant().with("ssoSessionIdleTimeout", "1800"))).isEmpty();
        assertThat(findings(compliant().with("ssoSessionIdleTimeout", "1801")))
                .containsExactly(new Failure("realm.sso-session-idle", Severity.ADVICE));
        assertThat(findings(compliant().with("ssoSessionMaxLifespan", "36000"))).isEmpty();
        assertThat(findings(compliant().with("ssoSessionMaxLifespan", "36001")))
                .containsExactly(new Failure("realm.sso-session-max", Severity.ADVICE));
    }

    @Test
    void thePasswordPolicy() {
        assertThat(findings(compliant().with(POLICY, DEFAULT_POLICY))).isEmpty();
        assertThat(findings(compliant().with(POLICY, DEFAULT_POLICY.replace("length(12)", "length(8)"))))
                .containsExactly(new Failure("realm.password-policy", Severity.ADVICE));
        assertThat(findings(compliant().with(POLICY, DEFAULT_POLICY.replace("length(12)", "length(100)"))))
                .isEmpty();
        assertThat(findings(compliant().with(POLICY, DEFAULT_POLICY.replace(" and notEmail(undefined)", ""))))
                .containsExactly(new Failure("realm.password-policy", Severity.ADVICE));
        assertThat(findings(
                        compliant().with(POLICY, DEFAULT_POLICY.replace("passwordHistory(3)", "passwordHistory(2)"))))
                .containsExactly(new Failure("realm.password-policy", Severity.ADVICE));
        assertThat(findings(
                        compliant().with(POLICY, DEFAULT_POLICY.replace("passwordHistory(3)", "passwordHistory(10)"))))
                .isEmpty();
        assertThat(failures(compliant().without(POLICY))).containsExactly("realm.password-policy");
    }

    @Test
    void refreshTokensAreRotated() {
        assertThat(findings(compliant().with("revokeRefreshToken", "false")))
                .containsExactly(new Failure("realm.refresh-token-rotation", Severity.ADVICE));
        assertThat(failures(compliant().without("revokeRefreshToken"))).containsExactly("realm.refresh-token-rotation");
    }

    @Test
    void offlineSessionsAreBounded() {
        assertThat(findings(compliant().with("offlineSessionMaxLifespanEnabled", "false")))
                .containsExactly(new Failure("realm.offline-session-lifespan", Severity.ADVICE));
        assertThat(failures(compliant().without("offlineSessionMaxLifespanEnabled")))
                .containsExactly("realm.offline-session-lifespan");
    }

    @Test
    void theSecurityHeaders() {
        assertThat(findings(compliant().with("browserSecurityHeaders.xFrameOptions", "SAMEORIGIN")))
                .isEmpty();
        assertThat(findings(compliant().with("browserSecurityHeaders.xFrameOptions", "ALLOW-FROM x")))
                .containsExactly(new Failure("realm.security-headers.x-frame-options", Severity.ADVICE));
        assertThat(findings(compliant()
                        .with(
                                "browserSecurityHeaders.contentSecurityPolicy",
                                "frame-src 'self'; frame-ancestors 'self'; object-src none;")))
                .isEmpty();
        assertThat(findings(compliant().with("browserSecurityHeaders.contentSecurityPolicy", "frame-src 'self'")))
                .containsExactly(new Failure("realm.security-headers.content-security-policy", Severity.ADVICE));
        assertThat(findings(compliant()
                        .with("browserSecurityHeaders.strictTransportSecurity", "max-age=31536000; includeSubDomains")))
                .isEmpty();
        assertThat(findings(compliant().with("browserSecurityHeaders.strictTransportSecurity", "max-age=0")))
                .containsExactly(new Failure("realm.security-headers.strict-transport-security", Severity.ADVICE));
        assertThat(findings(compliant().with("browserSecurityHeaders.strictTransportSecurity", "")))
                .containsExactly(new Failure("realm.security-headers.strict-transport-security", Severity.ADVICE));
    }

    @Test
    void eventsAreRecorded() {
        assertThat(findings(compliant().with("eventsEnabled", "false")))
                .containsExactly(new Failure("realm.events", Severity.ADVICE));
        assertThat(findings(compliant().with("adminEventsEnabled", "false")))
                .containsExactly(new Failure("realm.events", Severity.ADVICE));
        assertThat(failures(compliant().without("eventsEnabled"))).containsExactly("realm.events");
    }

    @Test
    void registrationAndDuplicateEmailsAreAdvised() {
        assertThat(findings(compliant().with("registrationAllowed", "true")))
                .containsExactly(new Failure("realm.registration.off", Severity.ADVICE));
        assertThat(findings(compliant().with("registrationAllowed", "false"))).isEmpty();
        assertThat(findings(compliant().with("duplicateEmailsAllowed", "true")))
                .containsExactly(new Failure("realm.duplicate-emails.off", Severity.ADVICE));
        assertThat(findings(compliant().with("duplicateEmailsAllowed", "false")))
                .isEmpty();
    }

    @Test
    void theDefaultScopesLeaveOutOfflineAccessAndWebOrigins() {
        assertThat(findings(compliant().withList("defaultDefaultClientScopes", "profile", "offline_access")))
                .containsExactly(new Failure("realm.default-scopes.no-offline-or-web-origins", Severity.REQUIRED));
        assertThat(failures(compliant().withList("defaultOptionalClientScopes", "address", "web-origins")))
                .containsExactly("realm.default-scopes.no-offline-or-web-origins");
        // The lists must be written: Keycloak gives offline_access and web-origins otherwise
        assertThat(failures(compliant().without("defaultDefaultClientScopes")))
                .containsExactly("realm.default-scopes.no-offline-or-web-origins");
        assertThat(failures(compliant().without("defaultOptionalClientScopes")))
                .containsExactly("realm.default-scopes.no-offline-or-web-origins");
    }

    @Test
    void anEmptyRealmIsReportedOnlyForTheNonCompliantDefaults() {
        assertThat(failures(new Realm(new LinkedHashMap<>())))
                .containsExactlyInAnyOrder(
                        "realm.brute-force",
                        "realm.password-policy",
                        "realm.refresh-token-rotation",
                        "realm.offline-session-lifespan",
                        "realm.events",
                        "realm.default-scopes.no-offline-or-web-origins");
    }

    @Test
    void defaultsAtRealmCreation() {
        Realm empty = new Realm(new LinkedHashMap<>()).with("realm", "demo");
        Map<KeyPath, KeyValue> values =
                ENGINE.defaults(RuleElement.REALM, empty.keys()).values();

        assertThat(text(values, "bruteForceProtected")).isEqualTo("true");
        assertThat(text(values, "failureFactor")).isEqualTo("5");
        assertThat(text(values, POLICY)).isEqualTo(DEFAULT_POLICY);
        assertThat(text(values, "revokeRefreshToken")).isEqualTo("true");
        assertThat(text(values, "offlineSessionMaxLifespanEnabled")).isEqualTo("true");
        assertThat(text(values, "eventsEnabled")).isEqualTo("true");
        assertThat(text(values, "adminEventsEnabled")).isEqualTo("true");
        assertThat(texts(values, "defaultDefaultClientScopes"))
                .containsExactly("role_list", "saml_organization", "profile", "email", "roles", "acr", "basic");
        assertThat(texts(values, "defaultOptionalClientScopes"))
                .containsExactly("address", "phone", "microprofile-jwt", "organization");
        assertThat(values.keySet().stream().map(KeyPath::toString))
                .doesNotContain("sslRequired", "accessTokenLifespan", "registrationAllowed");

        // The realm with the values written by the rules has no finding
        Realm created = empty;
        for (Map.Entry<KeyPath, KeyValue> entry : values.entrySet()) {
            created = created.put(entry.getKey().toString(), entry.getValue());
        }
        assertThat(findings(created)).isEmpty();
    }

    @Test
    void aTemplatedValueIsNotJudged() {
        Realm templated = compliant().with("sslRequired", "{{ssl}}").with("failureFactor", "{{factor}}");
        assertThat(failures(templated)).isEmpty();
        assertThat(verdict(templated).unverifiable())
                .extracting(Finding::ruleId)
                .contains("realm.ssl-required", "realm.brute-force.failure-factor");
    }

    private static String text(final Map<KeyPath, KeyValue> values, final String key) {
        return ((KeyValue.Scalar) values.get(KeyPath.parse(key))).value().raw();
    }

    private static List<String> texts(final Map<KeyPath, KeyValue> values, final String key) {
        return ((KeyValue.Listed) values.get(KeyPath.parse(key)))
                .values().stream().map(TemplatedValue::raw).toList();
    }

    private static Verdict verdict(final Realm realm) {
        return ENGINE.check(RuleElement.REALM, Optional.empty(), realm.keys(), CONTEXT);
    }

    private static List<Failure> findings(final Realm realm) {
        return ENGINE.report(RuleElement.REALM, realm.keys(), CONTEXT).stream()
                .map(finding -> new Failure(finding.ruleId(), finding.severity()))
                .toList();
    }

    private static List<String> failures(final Realm realm) {
        return findings(realm).stream().map(Failure::id).toList();
    }

    /** A realm that meets every rule, with the values the rules write at creation. */
    private static Realm compliant() {
        return new Realm(new LinkedHashMap<>())
                .with("realm", "demo")
                .with("bruteForceProtected", "true")
                .with("failureFactor", "5")
                .with(POLICY, DEFAULT_POLICY)
                .with("revokeRefreshToken", "true")
                .with("offlineSessionMaxLifespanEnabled", "true")
                .with("eventsEnabled", "true")
                .with("adminEventsEnabled", "true")
                .withList(
                        "defaultDefaultClientScopes",
                        "role_list",
                        "saml_organization",
                        "profile",
                        "email",
                        "roles",
                        "acr",
                        "basic")
                .withList("defaultOptionalClientScopes", "address", "phone", "microprofile-jwt", "organization");
    }

    private record Failure(String id, Severity severity) {}

    /** The view of a realm by key, as the rules read it. */
    private record Realm(Map<String, Object> values) {

        Realm with(final String key, final String value) {
            return copy(key, value);
        }

        Realm withList(final String key, final String... items) {
            return copy(key, List.of(items));
        }

        Realm without(final String key) {
            Map<String, Object> copy = new LinkedHashMap<>(this.values);
            copy.remove(key);
            return new Realm(copy);
        }

        Realm put(final String key, final KeyValue value) {
            return switch (value) {
                case KeyValue.Scalar scalar -> copy(key, scalar.value().raw());
                case KeyValue.Listed listed ->
                    copy(key, listed.values().stream().map(TemplatedValue::raw).toList());
                case KeyValue.Shapeless ignored -> this;
            };
        }

        private Realm copy(final String key, final Object value) {
            Map<String, Object> copy = new LinkedHashMap<>(this.values);
            copy.put(key, value);
            return new Realm(copy);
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
