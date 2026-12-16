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

package io.github.doriangrelu.keycloak.config.domain.definition.rules;

import static io.github.doriangrelu.keycloak.config.domain.definition.rules.RealmRulesFixtures.keys;
import static io.github.doriangrelu.keycloak.config.domain.definition.rules.RealmRulesFixtures.scalar;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ElementKeysTest {

    private static final KeyPath A = KeyPath.parse("a");
    private static final KeyPath B = KeyPath.parse("b");
    private static final KeyPath C = KeyPath.parse("c");

    private final ElementKeys element = keys("a", scalar("1"), "b", scalar("2"));

    @Test
    void changedSetsAMissingKey() {
        ElementKeys changed = this.element.changed(List.of(KeyChange.set(C, Optional.empty(), scalar("3"))));

        assertThat(changed).isEqualTo(keys("a", scalar("1"), "b", scalar("2"), "c", scalar("3")));
    }

    @Test
    void changedReplacesAWrittenKey() {
        ElementKeys changed = this.element.changed(List.of(KeyChange.set(A, Optional.of(scalar("1")), scalar("9"))));

        assertThat(changed.get(A)).contains(scalar("9"));
        assertThat(changed.get(B)).contains(scalar("2"));
    }

    @Test
    void changedRemovesAKey() {
        ElementKeys changed = this.element.changed(List.of(KeyChange.remove(B, scalar("2"))));

        assertThat(changed).isEqualTo(keys("a", scalar("1")));
    }

    @Test
    void changedAppliesTheChangesInOrderAndLeavesTheOthers() {
        ElementKeys changed = this.element.changed(
                List.of(KeyChange.set(C, Optional.empty(), scalar("3")), KeyChange.remove(C, scalar("3"))));

        assertThat(changed).isEqualTo(this.element);
        assertThat(this.element.changed(List.of())).isEqualTo(this.element);
    }

    @Test
    void aKeyChangeTellsWhatTheKeyWasAndBecomes() {
        KeyChange set = KeyChange.set(A, Optional.of(scalar("1")), scalar("9"));
        KeyChange remove = KeyChange.remove(A, scalar("1"));

        assertThat(set).isEqualTo(new KeyChange(A, Optional.of(scalar("1")), Optional.of(scalar("9"))));
        assertThat(remove).isEqualTo(new KeyChange(A, Optional.of(scalar("1")), Optional.empty()));
    }
}
