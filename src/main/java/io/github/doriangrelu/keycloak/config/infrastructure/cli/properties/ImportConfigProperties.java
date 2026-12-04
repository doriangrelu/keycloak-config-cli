/*-
 * ---license-start
 * keycloak-config-cli
 * ---
 * Copyright (C) 2017 - 2021 adorsys GmbH & Co. KG @ https://adorsys.com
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

package io.github.doriangrelu.keycloak.config.infrastructure.cli.properties;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.Collection;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "import", ignoreUnknownFields = false)
@Validated
@SuppressWarnings({"java:S107"})
public class ImportConfigProperties {

    @NotNull
    private final boolean validate;

    /** Computes and reports the changes of the import without applying them. */
    @NotNull
    private final boolean dryRun;

    @NotNull
    private final DryRunFormat dryRunFormat;

    /** File the dry run report is also written to, in its format; none by default. */
    private final String dryRunReportFile;

    @Valid
    private final ImportFilesProperties files;

    @Valid
    private final ImportEnvironmentProperties environment;

    @Valid
    private final ImportMustacheProperties mustache;

    @Valid
    private final ImportBehaviorsProperties behaviors;

    public ImportConfigProperties(
            @DefaultValue("true") final boolean validate,
            @DefaultValue("false") final boolean dryRun,
            @DefaultValue("TEXT") final DryRunFormat dryRunFormat,
            final String dryRunReportFile,
            @DefaultValue final ImportFilesProperties files,
            @DefaultValue final ImportEnvironmentProperties environment,
            @DefaultValue final ImportMustacheProperties mustache,
            @DefaultValue final ImportBehaviorsProperties behaviors) {
        this.validate = validate;
        this.dryRun = dryRun;
        this.dryRunFormat = dryRunFormat;
        this.dryRunReportFile = dryRunReportFile;
        this.files = files;
        this.environment = environment;
        this.mustache = mustache;
        this.behaviors = behaviors;
    }

    public boolean isValidate() {
        return this.validate;
    }

    public boolean isDryRun() {
        return this.dryRun;
    }

    public DryRunFormat getDryRunFormat() {
        return this.dryRunFormat;
    }

    public String getDryRunReportFile() {
        return this.dryRunReportFile;
    }

    /** Format of the dry run report. */
    public enum DryRunFormat {
        TEXT,
        JSON
    }

    public ImportFilesProperties getFiles() {
        return this.files;
    }

    public ImportEnvironmentProperties getEnvironment() {
        return this.environment;
    }

    public ImportMustacheProperties getMustache() {
        return this.mustache;
    }

    public ImportBehaviorsProperties getBehaviors() {
        return this.behaviors;
    }

    @SuppressWarnings("unused")
    public static class ImportFilesProperties {
        @NotNull
        private final Collection<String> locations;

        @NotNull
        private final Collection<String> excludes;

        @NotNull
        private final boolean includeHiddenFiles;

        public ImportFilesProperties(
                final Collection<String> locations,
                @DefaultValue final Collection<String> excludes,
                @DefaultValue("false") final boolean includeHiddenFiles) {
            this.locations = locations;
            this.excludes = excludes;
            this.includeHiddenFiles = includeHiddenFiles;
        }

        public Collection<String> getLocations() {
            return this.locations;
        }

        public Collection<String> getExcludes() {
            return this.excludes;
        }

        public boolean isIncludeHiddenFiles() {
            return this.includeHiddenFiles;
        }
    }

    @SuppressWarnings("unused")
    public static class ImportEnvironmentProperties {
        /** Mustache variable that holds the environment of the import; none by default. */
        private final String variable;

        public ImportEnvironmentProperties(final String variable) {
            this.variable = variable;
        }

        public String getVariable() {
            return this.variable;
        }
    }

    @SuppressWarnings("unused")
    public static class ImportMustacheProperties {
        @NotNull
        private final boolean enabled;

        @NotNull
        private final Map<String, String> variables;

        public ImportMustacheProperties(
                @DefaultValue("false") final boolean enabled, @DefaultValue final Map<String, String> variables) {
            this.enabled = enabled;
            this.variables = variables;
        }

        public boolean isEnabled() {
            return this.enabled;
        }

        public Map<String, String> getVariables() {
            return Map.copyOf(this.variables);
        }
    }

    @SuppressWarnings("unused")
    public static class ImportBehaviorsProperties {
        @NotNull
        private final boolean syncUserFederation;

        @NotNull
        private final boolean removeDefaultRoleFromUser;

        @NotNull
        private final boolean skipAttributesForFederatedUser;

        public ImportBehaviorsProperties(
                final boolean syncUserFederation,
                final boolean removeDefaultRoleFromUser,
                final boolean skipAttributesForFederatedUser) {
            this.syncUserFederation = syncUserFederation;
            this.removeDefaultRoleFromUser = removeDefaultRoleFromUser;
            this.skipAttributesForFederatedUser = skipAttributesForFederatedUser;
        }

        public boolean isSyncUserFederation() {
            return this.syncUserFederation;
        }

        public boolean isRemoveDefaultRoleFromUser() {
            return this.removeDefaultRoleFromUser;
        }

        public boolean isSkipAttributesForFederatedUser() {
            return this.skipAttributesForFederatedUser;
        }
    }
}
