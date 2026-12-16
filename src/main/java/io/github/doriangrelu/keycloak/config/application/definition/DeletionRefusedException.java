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

import io.github.doriangrelu.keycloak.config.application.common.ApplicationException;
import io.github.doriangrelu.keycloak.config.domain.definition.DeletionPlan;
import io.github.doriangrelu.keycloak.config.domain.definition.Origin;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citation;
import io.github.doriangrelu.keycloak.config.domain.definition.citation.Citing;
import java.util.ArrayList;
import java.util.List;

/**
 * The element is cited where the shell cannot remove the citation safely (ADR-015): a mapper of an identity provider,
 * the {@code authorizationSettings} of a client, a value with a placeholder that may name it. Nothing is written.
 */
public final class DeletionRefusedException extends ApplicationException {

    private final transient DeletionPlan plan;

    public DeletionRefusedException(final DeletionPlan plan) {
        super(message(plan));
        this.plan = plan;
    }

    /** The plan refused, with the citations to handle by hand. */
    public DeletionPlan plan() {
        return this.plan;
    }

    private static String message(final DeletionPlan plan) {
        List<String> lines = new ArrayList<>();
        lines.add(plan.element().label() + " cannot be deleted: handle these citations by hand first");
        for (Citation citation : plan.manual()) {
            lines.add(line(citation.citing(), citation.key() + ": " + citation.written(), ""));
        }
        for (Citation citation : plan.uncertain()) {
            lines.add(line(
                    citation.citing(), citation.key() + ": " + citation.written(), " (its placeholder may name it)"));
        }
        plan.mentions()
                .forEach(mention -> lines.add(line(mention.citing(), mention.key() + ": " + mention.text(), "")));
        return String.join("\n", lines);
    }

    private static String line(final Citing citing, final String value, final String why) {
        return "  " + position(citing.origin()) + "  " + citing.kind().label() + " " + citing.name() + "  " + value
                + why;
    }

    /** A line 0 stands for the root of the file. */
    private static String position(final Origin origin) {
        return origin.line() == 0 ? origin.file() : origin.file() + ":" + origin.line();
    }
}
