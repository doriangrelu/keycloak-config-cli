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

import java.util.List;

/**
 * The fixes of the rule findings of a realm, and the findings to fix by hand.
 *
 * @param fixes the fixes, the realm first, then the elements in the order of the files
 * @param byHand the non-conformities without fix, in the same order
 */
public record FixPlan(List<PlannedFix> fixes, List<ByHand> byHand) {

    public FixPlan {
        fixes = List.copyOf(fixes);
        byHand = List.copyOf(byHand);
    }
}
