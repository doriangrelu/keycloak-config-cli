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

package io.github.doriangrelu.keycloak.config.infrastructure.cli.shell;

import io.github.doriangrelu.keycloak.config.application.definition.Connection;
import io.github.doriangrelu.keycloak.config.application.definition.KeycloakAuthenticationException;
import io.github.doriangrelu.keycloak.config.application.definition.KeycloakUnreachableException;
import io.github.doriangrelu.keycloak.config.application.definition.RealmNotFoundOnTargetException;
import io.github.doriangrelu.keycloak.config.application.definition.port.KeycloakBuiltIns;
import io.github.doriangrelu.keycloak.config.domain.definition.RealmDefinition;
import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.BuiltIns;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The roles and clients Keycloak creates, for the shell (US-008-06). Connected with a realm opened: those Keycloak
 * created in that realm on the target, read once and kept by the session until the target, the realm or its content
 * on the target changes. Otherwise, or while the target has no such realm, those of the reference realm. A reading
 * that fails falls back on the reference realm, which is told once, with a short reason and never a value.
 *
 * <p>When the name of the realm in the files has a placeholder, its default roles ({@code default-roles-<realm>}) are
 * left out, as offline: their name is rendered for one environment only, and written in the files it would be wrong
 * on the others.
 */
public final class TargetBuiltIns implements KeycloakBuiltIns {

    static final String WARNING = "Keycloak built-in roles and clients read from the reference realm: ";

    private static final Logger logger = LoggerFactory.getLogger(TargetBuiltIns.class);
    private static final String ENVIRONMENT_PREFIX = "KCC_VAR_";

    private final KeycloakBuiltIns reference;
    private final ShellSession session;
    private final Function<String, Optional<RealmDefinition>> realms;
    private final Function<String, Optional<String>> environment;

    /**
     * @param reference the elements of the reference realm
     * @param realms the realm of a folder, as its files define it
     * @param environment the environment variables, by name
     */
    public TargetBuiltIns(
            final KeycloakBuiltIns reference,
            final ShellSession session,
            final Function<String, Optional<RealmDefinition>> realms,
            final Function<String, Optional<String>> environment) {
        this.reference = Objects.requireNonNull(reference, "reference");
        this.session = Objects.requireNonNull(session, "session");
        this.realms = Objects.requireNonNull(realms, "realms");
        this.environment = Objects.requireNonNull(environment, "environment");
    }

    /** The elements; a warning not told yet is kept for the next caller that can tell it. */
    @Override
    public synchronized BuiltIns builtIns() {
        return cached().builtIns();
    }

    @Override
    public synchronized BuiltIns builtIns(final Consumer<String> warnings) {
        CachedBuiltIns cached = cached();
        cached.takeWarning().ifPresent(warnings);
        return cached.builtIns();
    }

    private CachedBuiltIns cached() {
        Optional<Connection> connection = this.session.connection();
        Optional<String> folder = this.session.openedRealm();
        if (connection.isEmpty() || folder.isEmpty()) {
            return new CachedBuiltIns(null, null, this.reference.builtIns(), null);
        }
        String target = connection.get().target().name();
        // the name written in the files is read once for the kept elements; it is rendered again at each call, since
        // the values of the variables may change
        Optional<CachedBuiltIns> previous = this.session
                .cachedBuiltIns()
                .filter(cached -> cached.key() != null
                        && cached.key().target().equals(target)
                        && cached.key().folder().equals(folder.get()));
        CachedBuiltIns.WrittenName written =
                previous.map(CachedBuiltIns::written).orElseGet(() -> writtenName(folder.get()));
        RealmName name = realmName(written);
        CachedBuiltIns.Key key = new CachedBuiltIns.Key(target, folder.get(), name.rendered());
        Optional<CachedBuiltIns> kept = previous.filter(cached -> key.equals(cached.key()));
        if (kept.isPresent()) {
            return kept.get();
        }
        CachedBuiltIns read = name.rendered()
                .map(realm -> read(key, written, connection.get(), realm))
                .orElseGet(() -> fallback(key, written, name.unresolved()));
        this.session.cacheBuiltIns(read);
        return read;
    }

    private CachedBuiltIns read(
            final CachedBuiltIns.Key key,
            final CachedBuiltIns.WrittenName written,
            final Connection connection,
            final String realm) {
        try {
            return new CachedBuiltIns(
                    key, written, withoutRenderedDefaultRoles(connection.builtIns(realm), written, realm), null);
        } catch (RealmNotFoundOnTargetException e) {
            // not imported yet: Keycloak will create in it what the reference realm has
            return new CachedBuiltIns(key, written, this.reference.builtIns(), null);
        } catch (KeycloakUnreachableException e) {
            return fallback(key, written, "Keycloak unreachable");
        } catch (KeycloakAuthenticationException e) {
            return fallback(key, written, "Keycloak refused the reading");
        } catch (RuntimeException e) {
            // the message of the failure may quote a value: only its type is logged
            logger.debug(
                    "Keycloak built-in roles and clients not read: {}",
                    e.getClass().getName());
            return fallback(key, written, "the reading failed");
        }
    }

    private CachedBuiltIns fallback(
            final CachedBuiltIns.Key key, final CachedBuiltIns.WrittenName written, final String reason) {
        return new CachedBuiltIns(key, written, this.reference.builtIns(), WARNING + reason);
    }

    /**
     * Without {@code default-roles-<realm>} when the name of the realm in the files has a placeholder, as the reference
     * realm gives them offline (see {@code RoleCatalog} and the rule {@code group.defined-roles}).
     */
    private static BuiltIns withoutRenderedDefaultRoles(
            final BuiltIns read, final CachedBuiltIns.WrittenName written, final String realm) {
        if (written.name().filter(TemplatedValue::isTemplated).isEmpty()) {
            return read;
        }
        Set<String> realmRoles = new LinkedHashSet<>(read.realmRoles());
        realmRoles.remove("default-roles-" + realm.toLowerCase(Locale.ROOT));
        return new BuiltIns(read.clientIds(), realmRoles, read.clientRoles());
    }

    /** The {@code realm} key of the files of the folder, or why it cannot be read. */
    private CachedBuiltIns.WrittenName writtenName(final String folder) {
        try {
            return new CachedBuiltIns.WrittenName(this.realms.apply(folder).flatMap(RealmDefinition::realm), null);
        } catch (RuntimeException e) {
            return new CachedBuiltIns.WrittenName(Optional.empty(), "the realm files cannot be read");
        }
    }

    /**
     * The name of the realm on the target: its {@code realm} key rendered with the values the session knows, then
     * {@code KCC_VAR_<name>}, then the default value of each placeholder; nothing is asked.
     */
    private RealmName realmName(final CachedBuiltIns.WrittenName written) {
        if (written.unreadable() != null) {
            return RealmName.unresolved(written.unreadable());
        }
        Optional<TemplatedValue> name = written.name();
        if (name.isEmpty()) {
            return RealmName.unresolved("the realm files give no realm name");
        }
        Map<String, String> values = new HashMap<>();
        try {
            for (TemplatedValue.Variable variable : name.get().variables()) {
                Optional<String> value = this.session
                        .variables()
                        .get(variable.name())
                        .or(() -> this.environment.apply(ENVIRONMENT_PREFIX + variable.name()));
                if (value.isEmpty() && variable.defaultValue().isEmpty()) {
                    return RealmName.unresolved("variable '" + variable.name() + "' has no value");
                }
                value.ifPresent(known -> values.put(variable.name(), known));
            }
        } catch (RuntimeException e) {
            return RealmName.unresolved("the realm name is not valid");
        }
        return new RealmName(Optional.of(name.get().rendered(values)), null);
    }

    /** The rendered name of the realm, or why it has none. */
    private record RealmName(Optional<String> rendered, String unresolved) {

        static RealmName unresolved(final String reason) {
            return new RealmName(Optional.empty(), reason);
        }
    }
}
