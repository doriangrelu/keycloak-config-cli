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

import io.github.doriangrelu.keycloak.config.domain.definition.TemplatedValue;
import io.github.doriangrelu.keycloak.config.domain.definition.rules.BuiltIns;
import java.util.Objects;
import java.util.Optional;

/**
 * The roles and clients Keycloak creates, as read for a realm of a target and kept by the session; with the warning
 * of a fallback on the reference realm, told once.
 */
final class CachedBuiltIns {

    /**
     * What the elements were read for.
     *
     * @param realm the rendered name of the realm; empty when it could not be rendered
     */
    record Key(String target, String folder, Optional<String> realm) {}

    /**
     * The {@code realm} key of the files, as read when the elements were read.
     *
     * @param unreadable why the files could not be read, or {@code null}
     */
    record WrittenName(Optional<TemplatedValue> name, String unreadable) {}

    private final Key key;
    private final WrittenName written;
    private final BuiltIns builtIns;
    private String warning;

    /**
     * @param key what they were read for; {@code null} when they are not kept
     * @param written the name of the realm in the files; {@code null} when they are not kept
     * @param warning the warning of a fallback, or {@code null}
     */
    CachedBuiltIns(final Key key, final WrittenName written, final BuiltIns builtIns, final String warning) {
        this.key = key;
        this.written = written;
        this.builtIns = Objects.requireNonNull(builtIns, "builtIns");
        this.warning = warning;
    }

    Key key() {
        return this.key;
    }

    WrittenName written() {
        return this.written;
    }

    BuiltIns builtIns() {
        return this.builtIns;
    }

    /** The warning, the first time only. */
    Optional<String> takeWarning() {
        Optional<String> taken = Optional.ofNullable(this.warning);
        this.warning = null;
        return taken;
    }
}
