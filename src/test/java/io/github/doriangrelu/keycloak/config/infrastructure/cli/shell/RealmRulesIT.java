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

import static org.assertj.core.api.Assertions.assertThat;

import io.github.doriangrelu.keycloak.config.application.definition.ReadRealms;
import io.github.doriangrelu.keycloak.config.application.definition.RuleBook;
import io.github.doriangrelu.keycloak.config.infrastructure.cli.CommandLineConfiguration;
import io.github.doriangrelu.keycloak.config.infrastructure.cli.ShellAdaptersConfiguration;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.shell.core.ShellRunner;
import org.springframework.shell.core.autoconfigure.SpringShellAutoConfiguration;
import org.springframework.shell.core.command.CommandParser;
import org.springframework.shell.core.command.CommandRegistry;

/** The built-in hardening rules for the realm, through the shell in script mode. */
class RealmRulesIT {

    @TempDir
    Path root;

    private ApplicationContextRunner contexts() {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(SpringShellAutoConfiguration.class))
                .withUserConfiguration(
                        CommandLineConfiguration.class,
                        ShellCommandConfiguration.class,
                        ShellAdaptersConfiguration.class)
                .withPropertyValues(
                        "run.operation=SHELL",
                        "shell.root=" + this.root.toString().replace('\\', '/'));
    }

    private record Outcome(int exitCode, String output) {}

    private Outcome script(final AssertableApplicationContext context, final String... lines) throws Exception {
        Path file = this.root.resolve("session.kcc");
        Files.writeString(file, String.join("\n", lines) + "\n", StandardCharsets.UTF_8);
        StringWriter output = new StringWriter();
        ShellLauncher launcher = new ShellLauncher(
                new ShellProperties(this.root, null, null, null, file, null),
                context.getBean(RuleBook.class),
                context.getBean(ReadRealms.class),
                context.getBean(ShellSession.class),
                context.getBean(CommandParser.class),
                context.getBean(CommandRegistry.class),
                context.getBeanProvider(ShellRunner.class),
                new PrintWriter(output, true),
                context.getBean(ConnectionCommands.class));
        launcher.run(new DefaultApplicationArguments());
        return new Outcome(launcher.getExitCode(), output.toString());
    }

    private void realmFile(final String content) throws Exception {
        Path folder = Files.createDirectories(this.root.resolve("demo"));
        Files.writeString(folder.resolve("00-realm.yaml"), content, StandardCharsets.UTF_8);
    }

    @Test
    void aCreatedRealmHasNoFinding() {
        contexts().run(context -> {
            Outcome outcome =
                    script(context, "realm create --folder demo --realm demo --format yaml", "realm open demo");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output())
                    .doesNotContain("Rule findings:")
                    .doesNotContain("still to fix")
                    .doesNotContain("[advice]")
                    .doesNotContain("[required]");
        });
    }

    @Test
    void aMinimalRealmIsReportedForTheNonCompliantDefaultsOnly() {
        contexts().run(context -> {
            realmFile("realm: demo\nenabled: true\n");

            Outcome outcome = script(context, "realm open demo");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output())
                    .contains("Rule findings:")
                    .contains("realm.brute-force:")
                    .contains("realm.password-policy:")
                    .contains("realm.refresh-token-rotation:")
                    .contains("realm.offline-session-lifespan:")
                    .contains("realm.events:")
                    .contains("realm.default-scopes.no-offline-or-web-origins:")
                    .doesNotContain("realm.ssl-required")
                    .doesNotContain("realm.brute-force.failure-factor")
                    .doesNotContain("realm.access-token-lifespan")
                    .doesNotContain("realm.sso-session")
                    .doesNotContain("realm.security-headers")
                    .doesNotContain("realm.registration")
                    .doesNotContain("realm.duplicate-emails");
        });
    }

    @Test
    void aRealmWithWeakSettingsIsReported() {
        contexts().run(context -> {
            realmFile("""
                    realm: demo
                    enabled: true
                    sslRequired: none
                    bruteForceProtected: true
                    failureFactor: 30
                    accessTokenLifespan: 3600
                    registrationAllowed: true
                    """);

            Outcome outcome = script(context, "realm open demo");

            assertThat(outcome.exitCode()).as(outcome.output()).isZero();
            assertThat(outcome.output())
                    .contains("realm.ssl-required:")
                    .contains("realm.brute-force.failure-factor:")
                    .contains("realm.access-token-lifespan:")
                    .contains("realm.registration.off:")
                    .doesNotContain("realm.brute-force:");
        });
    }
}
