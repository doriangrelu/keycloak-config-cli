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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.doriangrelu.keycloak.config.application.definition.ClientSecrets;
import io.github.doriangrelu.keycloak.config.application.definition.ConnectTarget;
import io.github.doriangrelu.keycloak.config.application.definition.Connection;
import io.github.doriangrelu.keycloak.config.application.definition.ExtractedRealm;
import io.github.doriangrelu.keycloak.config.application.definition.KeycloakUnreachableException;
import io.github.doriangrelu.keycloak.config.application.definition.MissingAnswerException;
import io.github.doriangrelu.keycloak.config.application.definition.RealmSnapshot;
import io.github.doriangrelu.keycloak.config.application.definition.UnknownTargetException;
import io.github.doriangrelu.keycloak.config.application.definition.port.KeycloakConnector;
import io.github.doriangrelu.keycloak.config.application.definition.port.Questions;
import io.github.doriangrelu.keycloak.config.application.definition.port.Targets;
import io.github.doriangrelu.keycloak.config.application.importation.ImportFile;
import io.github.doriangrelu.keycloak.config.application.importation.ImportReport;
import io.github.doriangrelu.keycloak.config.domain.definition.GrantType;
import io.github.doriangrelu.keycloak.config.domain.definition.Target;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.shell.core.InputReader;

/** The commands that connect, disconnect and list the targets, on doubles of the targets and of Keycloak. */
class ConnectionCommandsTest {

    private static final Target LOCAL = target("local", GrantType.PASSWORD);
    private static final Target DEV = target("dev-eu", GrantType.CLIENT_CREDENTIALS);

    private final List<String> events = new ArrayList<>();
    private final Map<String, String> environment = new HashMap<>();
    private final List<String> askedPrompts = new ArrayList<>();
    private final List<String> typed = new ArrayList<>();
    private final Map<String, String> secretsSeen = new HashMap<>();
    private final List<String> unreachable = new ArrayList<>();
    private final List<String> failingToClose = new ArrayList<>();
    private final ShellSession session = new ShellSession();
    private final StringWriter output = new StringWriter();

    private final KeycloakConnector connector = (target, secret) -> {
        if (this.unreachable.contains(target.name())) {
            throw new KeycloakUnreachableException(target, "Connection refused", null);
        }
        this.events.add("open " + target.name());
        this.secretsSeen.put(target.name(), secret);
        return new RecordingConnection(target, this.events, this.failingToClose.contains(target.name()));
    };

    private final ConnectionCommands commands = new ConnectionCommands(
            new ConnectTarget(
                    new Targets() {
                        @Override
                        public List<Target> all() {
                            return List.of(LOCAL, DEV);
                        }

                        @Override
                        public Optional<Target> find(final String name) {
                            return all().stream()
                                    .filter(target -> target.name().equals(name))
                                    .findFirst();
                        }
                    },
                    this.connector),
            this.session,
            this.environment::get);

    private static Target target(final String name, final GrantType grantType) {
        return new Target(
                name,
                "http://" + name + ":8080",
                "master",
                grantType == GrantType.PASSWORD ? "admin-cli" : "kcc-dev",
                grantType,
                grantType == GrantType.PASSWORD ? Optional.of("admin") : Optional.empty(),
                true,
                Duration.ofSeconds(10));
    }

    private Questions questions() {
        InputReader reader = new InputReader() {
            @Override
            public char[] readPassword(final String prompt) {
                ConnectionCommandsTest.this.askedPrompts.add(prompt);
                return ConnectionCommandsTest.this.typed.isEmpty()
                        ? null
                        : ConnectionCommandsTest.this.typed.removeFirst().toCharArray();
            }
        };
        return new ConsoleQuestions(reader, new PrintWriter(this.output, true));
    }

    @Test
    void theEnvironmentPasswordIsUsedWithoutAskingAnything() {
        this.environment.put("KCC_LOCAL_PASSWORD", "from-env");

        String result = this.commands.connect("local", questions());

        assertThat(result).isEqualTo("✔ Connected to local (http://local:8080, Keycloak 26.5.3)");
        assertThat(this.secretsSeen).containsEntry("local", "from-env");
        assertThat(this.askedPrompts).isEmpty();
        assertThat(this.session.connection()).isPresent();
    }

    @Test
    void inAColouredSessionTheConnectionAndTheTargetsAreInColour() {
        this.session.useStyle(ShellStyle.of(true, false, StandardCharsets.UTF_8));
        ShellStyle style = this.session.style();
        this.environment.put("KCC_LOCAL_PASSWORD", "a");
        this.environment.put("KCC_DEV_EU_SECRET", "b");

        String connected = this.commands.connect("local", questions());
        String targets = this.commands.list();
        String disconnected = this.commands.disconnect();

        assertThat(connected)
                .isEqualTo(style.paint(Tone.SUCCESS, "✔ Connected to local (http://local:8080, Keycloak 26.5.3)"));
        assertThat(targets)
                .isEqualTo(style.paint(Tone.NAME, "local")
                        + style.paint(Tone.MUTED, "  http://local:8080  password  (connected)")
                        + System.lineSeparator()
                        + style.paint(Tone.NAME, "dev-eu")
                        + style.paint(Tone.MUTED, "  http://dev-eu:8080  client_credentials"));
        assertThat(disconnected).isEqualTo(style.paint(Tone.SUCCESS, "✔ Disconnected from local"));
    }

    @Test
    void aColouredWarningAboutThePreviousConnectionIsInYellow() {
        this.session.useStyle(ShellStyle.of(true, false, StandardCharsets.UTF_8));
        this.environment.put("KCC_LOCAL_PASSWORD", "a");
        this.environment.put("KCC_DEV_EU_SECRET", "b");
        this.failingToClose.add("local");
        this.commands.connect("local", questions());

        String result = this.commands.connect("dev-eu", questions());

        assertThat(result)
                .contains(this.session
                        .style()
                        .paint(
                                Tone.WARNING,
                                "⚠ Warning: the previous connection to local could not be closed cleanly"));
    }

    @Test
    void theEnvironmentSecretOfAClientIsReadFromTheSecretVariable() {
        this.environment.put("KCC_DEV_EU_SECRET", "client-secret");
        this.environment.put("KCC_DEV_EU_PASSWORD", "not-this-one");

        this.commands.connect("dev-eu", questions());

        assertThat(this.secretsSeen).containsEntry("dev-eu", "client-secret");
    }

    @Test
    void aMissingPasswordIsAskedForTheUser() {
        this.typed.add("typed-password");

        this.commands.connect("local", questions());

        assertThat(this.secretsSeen).containsEntry("local", "typed-password");
        // the questions write the prompt; the reader only reads the hidden input, once
        assertThat(this.askedPrompts).hasSize(1);
        assertThat(this.output.toString()).contains("Password of 'admin'", "KCC_LOCAL_PASSWORD");
        assertThat(this.output.toString()).doesNotContain("typed-password");
    }

    @Test
    void aMissingSecretIsAskedForTheClient() {
        this.typed.add("typed-secret");

        this.commands.connect("dev-eu", questions());

        assertThat(this.askedPrompts).hasSize(1);
        assertThat(this.output.toString()).contains("Secret of client 'kcc-dev'", "KCC_DEV_EU_SECRET");
    }

    @Test
    void aBlankVariableCountsAsMissing() {
        this.environment.put("KCC_LOCAL_PASSWORD", "  ");
        this.typed.add("typed-password");

        this.commands.connect("local", questions());

        assertThat(this.secretsSeen).containsEntry("local", "typed-password");
    }

    @Test
    void inScriptModeAMissingSecretNamesTheVariableToSet() {
        assertThatThrownBy(() -> this.commands.connect("local", questions()))
                .isInstanceOf(MissingAnswerException.class)
                .hasMessageContaining("KCC_LOCAL_PASSWORD");
        assertThat(this.session.connection()).isEmpty();
    }

    @Test
    void anUnknownTargetListsTheKnownOnes() {
        assertThatThrownBy(() -> this.commands.connect("prod", questions()))
                .isInstanceOf(UnknownTargetException.class)
                .hasMessageContaining("local, dev-eu");
    }

    @Test
    void switchingTargetsClosesThePreviousConnectionAfterTheNewOneIsOpen() {
        this.environment.put("KCC_LOCAL_PASSWORD", "a");
        this.environment.put("KCC_DEV_EU_SECRET", "b");

        this.commands.connect("local", questions());
        this.commands.connect("dev-eu", questions());

        assertThat(this.events).containsExactly("open local", "open dev-eu", "close local");
        assertThat(this.session.connection()).map(c -> c.target().name()).contains("dev-eu");
    }

    @Test
    void aPreviousConnectionThatCannotBeClosedDoesNotFailTheSwitch() {
        this.environment.put("KCC_LOCAL_PASSWORD", "a");
        this.failingToClose.add("local");
        this.environment.put("KCC_DEV_EU_SECRET", "b");
        this.commands.connect("local", questions());

        String result = this.commands.connect("dev-eu", questions());

        assertThat(result)
                .startsWith("✔ Connected to dev-eu (http://dev-eu:8080, Keycloak 26.5.3)")
                .contains("⚠ Warning")
                .contains("local");
        assertThat(this.session.connection()).map(c -> c.target().name()).contains("dev-eu");
    }

    @Test
    void aFailedSwitchKeepsThePreviousConnection() {
        this.environment.put("KCC_LOCAL_PASSWORD", "a");
        this.environment.put("KCC_DEV_EU_SECRET", "b");
        this.commands.connect("local", questions());
        this.unreachable.add("dev-eu");

        assertThatThrownBy(() -> this.commands.connect("dev-eu", questions()))
                .isInstanceOf(KeycloakUnreachableException.class);

        assertThat(this.events).containsExactly("open local");
        assertThat(this.session.connection()).map(c -> c.target().name()).contains("local");
    }

    @Test
    void disconnectWithoutConnectionSaysSo() {
        assertThat(this.commands.disconnect()).isEqualTo("Not connected: use 'connect <target>'");
    }

    @Test
    void disconnectClosesTheConnection() {
        this.environment.put("KCC_LOCAL_PASSWORD", "a");
        this.commands.connect("local", questions());

        assertThat(this.commands.disconnect()).isEqualTo("✔ Disconnected from local");

        assertThat(this.events).containsExactly("open local", "close local");
        assertThat(this.session.connection()).isEmpty();
    }

    @Test
    void targetListMarksTheConnectedOne() {
        this.environment.put("KCC_DEV_EU_SECRET", "b");
        assertThat(this.commands.list())
                .isEqualTo("local  http://local:8080  password" + System.lineSeparator()
                        + "dev-eu  http://dev-eu:8080  client_credentials");

        this.commands.connect("dev-eu", questions());

        assertThat(this.commands.list())
                .isEqualTo("local  http://local:8080  password" + System.lineSeparator()
                        + "dev-eu  http://dev-eu:8080  client_credentials  (connected)");
    }

    @Test
    void closingTheSessionClosesTheConnection() {
        this.environment.put("KCC_LOCAL_PASSWORD", "a");
        this.commands.connect("local", questions());

        this.session.close();
        this.session.close();

        assertThat(this.events).containsExactly("open local", "close local");
        assertThat(this.session.connection()).isEmpty();
    }

    @Test
    void thePromptShowsTheRealmAndTheTarget() {
        ShellPrompt prompt = new ShellPrompt(this.session);
        assertThat(prompt.text()).isEqualTo("kcc>");

        this.session.open("shop");
        assertThat(prompt.text()).isEqualTo("kcc:shop>");

        this.environment.put("KCC_LOCAL_PASSWORD", "a");
        this.commands.connect("local", questions());
        assertThat(prompt.text()).isEqualTo("kcc:shop@local>");

        this.commands.disconnect();
        assertThat(prompt.text()).isEqualTo("kcc:shop>");
    }

    @Test
    void thePromptShowsTheTargetAlone() {
        this.environment.put("KCC_LOCAL_PASSWORD", "a");
        this.commands.connect("local", questions());

        assertThat(new ShellPrompt(this.session).text()).isEqualTo("kcc@local>");
    }

    private static final class RecordingConnection implements Connection {

        private final Target target;
        private final List<String> events;
        private boolean closed;
        private final boolean failingToClose;

        RecordingConnection(final Target target, final List<String> events, final boolean failingToClose) {
            this.target = target;
            this.events = events;
            this.failingToClose = failingToClose;
        }

        @Override
        public Target target() {
            return this.target;
        }

        @Override
        public String keycloakVersion() {
            return "26.5.3";
        }

        @Override
        public ImportReport dryRun(final List<ImportFile> files) {
            throw new UnsupportedOperationException("no import in this test");
        }

        @Override
        public ImportReport apply(final List<ImportFile> files) {
            throw new UnsupportedOperationException("no import in this test");
        }

        @Override
        public ExtractedRealm extract(final String realm, final boolean withUsers) {
            throw new UnsupportedOperationException("no extraction in this test");
        }

        @Override
        public RealmSnapshot snapshot(final String realm) {
            throw new UnsupportedOperationException("no snapshot in this test");
        }

        @Override
        public ClientSecrets clientSecrets(final String realm) {
            throw new UnsupportedOperationException("no extraction in this test");
        }

        @Override
        public io.github.doriangrelu.keycloak.config.domain.definition.rules.BuiltIns builtIns(final String realm) {
            throw new UnsupportedOperationException("no built-ins in this test");
        }

        @Override
        public void close() {
            if (!this.closed) {
                this.closed = true;
                this.events.add("close " + this.target.name());
                if (this.failingToClose) {
                    throw new IllegalStateException("cannot close " + this.target.name());
                }
            }
        }
    }
}
