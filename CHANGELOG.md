# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [7.0.0-rc.8] - 2026-12-17

Eighth release candidate of 7.0.0: the shell shows the detail of an element and the settings of a realm, deletes an element with its citations, and checks and fixes the rule findings of a realm.

### Added

- Shell: `realm show [--full]` shows the settings of the realm after its clients, roles and groups (`Settings:`): the top-level keys of the files, objects flattened (`smtpServer.host`), values as written, a secret written in a file shown as `(hidden)`, lists of objects summarised until `--full`. A key written differently in two files (environment files) gets one line per value with its files. The rule findings of the realm follow (`Rule findings:`).
- Shell: `client show <clientId>`, `role show <name> [--client <clientId>]` and `group show <path>` show the detail of an element read from the files: its positions, its fields, the keys the shell does not model (`Other keys:`, `--full` for the lists of objects), what cites it (`Used by:`) and its rule findings. A secret written in a file is shown as `(hidden)`; a placeholder is shown as written.
- Shell: `client delete <clientId>`, `role delete <name> [--client <clientId>]` and `group delete <path>` delete an element from the files of the realm. The command shows a plan (the element, its roles, its sub-groups, its service account, each citation it removes, with file and line), asks `Delete these elements?` (default: no) and writes after a yes, or with `--apply`; in a script without `--apply` nothing is written (`Nothing written: run again with --apply`). A citation that cannot be removed by the shell (identity provider mapper, `authorizationSettings` of another client, a placeholder that may designate the element) or an element created by Keycloak is refused with exit code `2`, nothing written. A type key is never removed: the last element of a type leaves an empty list and a warning. Connected, the plan is followed by what the next import will delete on the target.
- Shell: `rules check` lists every rule finding of the opened realm, each marked `(fixable)` when the correction is deduced from the rule (default value, `equals`, `absent`, forbidden values of a list) or `(by hand)`. It reads the files only, writes nothing, and ends with code `0` even with `[required]` findings. A value with a placeholder is listed under `Not checked (placeholders):`.
- Shell: `rules fix [--severity required|advice] [--rule <id>]... [--apply]` computes the fixes of the rule findings of the opened realm, shows them as a checklist `Fixes to apply` (all checked, Space unchecks), writes the ones left checked into the files that hold the keys (a realm key in each file that writes it, environment files included; a client, role or group found in several files in each copy), then evaluates the rules again and says what is still to fix. The findings that cannot be fixed are listed under `To fix by hand:`. In a script nothing is written without `--apply` (code `0`). A client whose type changes (`type: custom -> spa`) gets no default of the new type in the same pass: a second `rules fix` proposes them. A read-only realm, an unformatted file or a file changed since the plan is refused with exit code `2`, nothing written.

## [7.0.0-rc.7] - 2026-12-09

Seventh release candidate of 7.0.0: the shell proposes the URLs of a client from the variables of the realm, and the documentation is reorganized.

### Added

- Shell: `client create` of a front-end or web application chooses its URL among the variables of the realm that start a URL, a new variable named after the client (`shop-web` gives `{{shopWebUrl}}`) or a typed value, and proposes from it the root URL, the base URL, the redirect URIs, the post logout redirect URIs and the web origins. New options `--root-url` and `--post-logout-redirect-uris`; with `--url`, a script now also writes the root URL, the base URL (`/`) and the post logout redirect URIs.
- Shell: `client edit` asks the URLs of a client, the front-channel logout URL, and for a web application the back-channel logout URL and the admin URL (options `--base-url`, `--frontchannel-logout-url`, `--backchannel-logout-url`, `--admin-url`). A service or an API with redirect URIs or web origins is offered their removal.

### Changed

- Documentation reorganized in three parts: Get started (installation, first import, how it works, shell basics), Going further (templating, environment files, protected resources, dry run and CI, normalization, the shell's connected mode, realm layouts and rules, migration from 6.x) and Reference. Pages are shorter, and the old page paths (`documentation/concepts/`, `configuration/`, `examples/`, `shell/`, `getting-started/quick-start.md` and `usage-guide.md`) are gone. See [the documentation index](documentation/README.md).

## [7.0.0-rc.6] - 2026-12-09

Sixth release candidate of 7.0.0: the targets of the shell go through the proxy of the application, or a proxy of their own.

### Added

- Shell: a target of `kcc-targets.yaml` takes `http-proxy`, a proxy of its own (`scheme://hostname:port`) or `none` to reach its server without the proxy of the application. A proxy with a user or a password is refused.

### Fixed

- Shell: `connect` and `shell.target` go through the proxy given to the application (`keycloak.http-proxy`, `KEYCLOAK_HTTPPROXY`), as the import does; a target ignored it.

## [7.0.0-rc.5] - 2026-12-08

Fifth release candidate of 7.0.0: the shell gets an interactive terminal (arrow-key lists, Ctrl+C cancels the command), realm sub-folders, and colours, clearer messages and a coloured help.

### Added

- Shell: in a terminal, a choice is made with the arrow keys (Space checks an option when several are allowed, typing filters a list of more than 8 options, Enter confirms), and Ctrl+C abandons the command being answered (`Command cancelled.`) while Ctrl+D at the prompt quits. Without a terminal (pipe, script) the numbered choices are unchanged. See [Keyboard](documentation/getting-started/shell-basics.md#keyboard).
- Shell: a realm folder owns its sub-folders, at any depth. The realm files of `clients/`, `roles/` and so on belong to the realm of the folder, named by their path (`clients/20-web.yaml`) and read in the order of the command-line import; hidden files and folders are not read, and a linked sub-folder is not walked (the command-line import with `**` follows it). `realm reorganize` brings the files of the sub-folders to the standard files and removes the sub-folders it empties. See [Two layouts](documentation/advanced/shell-realm-layouts.md#two-layouts).
- Shell: colours and breathing room in an interactive terminal session: green for success, yellow for warnings and advice, red for errors and required rules, cyan for the opened realm and bold cyan for names, grey for help and defaults, blank lines before each question and around the result of each command. `help` shows its groups and sections in bold and the names of the commands and options in bold cyan; an unknown command is an error (`✖ Command x not found`) followed by that list. Each outcome has a symbol (`✔ ⚠ ✖ ❯` in an interactive session; the launcher output of scripts and `shell.command` that is not UTF-8 gets `OK ! X >`), so the meaning never rests on colour alone. Colours are off with `NO_COLOR` (defined and not empty), in script mode (`shell.command`, `shell.script`), with a redirected output and in a `dumb` terminal: none of those outputs holds an escape sequence. The command-line import and normalization are unchanged. See [Colours](documentation/getting-started/shell-basics.md#colours).

### Changed

- Shell: a root that holds realm files and realm folders is no longer refused. A realm folder whose files declare different realms is refused instead, with exit code `2`: `The files of the realm folder '<folder>' declare different realms: ...`.
- Shell: realm files in sub-folders of a realm folder, ignored by the rc.4 shell (an old export in `backup/`, say), are now loaded, dry-run, imported, formatted and reorganized by the shell: move or rename such files out of the realm folder (or start the file name with `.`) to keep them out.
- Shell: a file of an environment (`20-clients.qua.yaml`) is never the target of a new element, and `realm reorganize` leaves it in place (`Kept for its environment: <file>`). In the shell, a file left out for the environment is shown by its path in the realm folder.
- Shell: a proposal is written `(default: <value>)`; an optional answer has a help line (`Enter keeps the default · - for none`, or `Enter for none`) and is typed on the next line after `❯`. The choices of the client type and of the secret say what they imply, and the messages end with what to do next. The results start with `✔`, and the lines under a written element are `Set by the rules:`, `[advice]`, `[required] … (still to fix)` and `Not checked (placeholders)`. An error shows `✖ <message>` in red in an interactive session; in script mode the message is written as it is, without `Unable to run command`. Scripts that read these texts need the new ones. See [Shell Commands](documentation/reference/shell-commands.md).

### Fixed

- Shell: a question writes its prompt once instead of twice, and a secret that cannot be hidden warns once, then asks once.
- Shell: in an interactive terminal session, non-ASCII characters (accents, dashes, check marks) are written in the encoding of the terminal and no longer garbled. The output of `shell.command`, `shell.script` and the start of the shell keeps the encoding of standard output (`stdout.encoding`, the code page of a Windows console).

## [7.0.0-rc.4] - 2026-12-04

Fourth release candidate of 7.0.0: the shell recognises realm folders on its own (one folder per realm, or a root that is the folder of a single realm), and each release holds the checksum and the provenance attestation of the JAR.

### Added

- Each release holds the SHA-256 checksum of the JAR (`keycloak-config-cli-<version>.jar.sha256`), and the JAR has a build provenance attestation, signed with Sigstore by the release workflow: `gh attestation verify keycloak-config-cli-<version>.jar --repo doriangrelu/keycloak-config-cli` proves it was built from this repository. See [Verifying the download](documentation/getting-started/installation.md#verify-the-download-optional).
- Shell: two layouts of `shell.root`. A root that is itself the folder of a single realm (realm files and no realm subfolder) is now supported: `realm list` shows the folder name alone, `realm open` and `shell.realm` accept its name or `.`, the prompt shows it, and `kcc-targets.yaml` is read in that folder. `realm create` and `realm extract` are refused there (exit code `2`, start the shell on the parent folder). Without `shell.realm`, the realm is opened at start when the folder leaves no doubt, and the shell says so: the single-realm root in every mode, the only realm folder of the root in an interactive session only. A root that holds both realm files and realm folders is refused with exit code `2`. See [Two layouts](documentation/advanced/shell-realm-layouts.md#two-layouts).

### Changed

- Shell: only the files that declare a top-level `realm` key belong to a realm folder. `realm list` and `realm open` see only such folders (a folder without a realm file, such as `bin/`, is no longer a realm), and a file without a `realm` key, `kcc-targets.yaml` included, is ignored by the load, `realm format`, `realm reorganize`, `realm dry-run` and `realm import`. The command-line import is unchanged.

## [7.0.0-rc.3] - 2026-12-04

Third release candidate of 7.0.0: import files that belong to one environment.

### Added

- Environment-specific import files: with `import.environment.variable=<variable>`, a file named `<name>.<env>.json` (or `.yaml`, `.yml`) is imported only when the variable has the value `<env>`, compared as written; a file without that segment is imported everywhere. The variable is the Mustache variable that already prefixes the name of the realm, and its value comes from `import.mustache.variables.<variable>` then `KCC_VAR_<variable>`, never from the default value of a placeholder; without a value the import fails with exit code `2` before anything is changed. Each file left out is shown, at the import and at the dry run: `Skipped for environment 'prod': 20-clients.qua.yaml (environment 'qua')`, so a typing error is seen at once; a skipped file is never rendered. In the shell, `realm dry-run` and `realm import` keep the same files, the value coming from `--var`, the session, `KCC_VAR_<variable>` or a question. Without the property nothing changes; once it is set, a dot in a file name (`20-app.v2.json`) makes it an environment file. A type declared only in environment files is not cleaned in the other environments: declare it in a common file, with an empty list if needed. See [Environment-Specific Files](documentation/advanced/environment-files.md).

## [7.0.0-rc.2] - 2026-12-03

Second release candidate of 7.0.0: built-in hardening rules in the shell, for clients, for the realm and for its default role.

### Added

- Shell: the rule `realm.default-roles.no-offline-access` (advice) reports a default role of the realm, `default-roles-<realm>` written under `roles.realm`, that composes `offline_access` or `uma_authorization`. `realm create` now also writes the file `30-roles` with that role, without those two composites (`composites.realm: []`, and `view-profile` and `manage-account` of `account`), unless the rule is switched off or the realm name has a placeholder, and says that the realm roles are declared. The realm roles are therefore declared from the creation: `role create` on a new realm no longer asks for `--declare-type`, and an import of files made by `realm create` deletes the realm roles of an existing realm that the files do not declare (see them with `realm dry-run`; use `realm extract` for an existing realm). The import never applies the top-level `defaultRole` key: the composites of the default role are set by a `roles.realm` entry named `default-roles-<realm>`, replaced per part, as documented in [Default Roles](documentation/reference/resources/roles.md#default-roles).
- Rules of the shell: the `at-most` and `at-least` operators compare a value with an integer limit (`at-most: 300`), for numeric settings such as token lifespans. A value that is not an integer, or holds a placeholder, is not verifiable; a missing key fails the check. See [Operators](documentation/advanced/shell-rules.md#operators).
- Shell hardening rules for clients, built in and active for everybody: no implicit flow and no password grant (required), no wildcard in the host of a redirect URI, redirect URIs in `https` (`localhost`, `127.0.0.1` and private schemes allowed), no `*` in the web origins or the post logout redirect URIs, no `offline_access` or `web-origins` scope (required), a lightweight access token (required), PKCE with `S256` for a web application, no full scope, and the device and CIBA grants off (advice). A new client is created with `fullScopeAllowed: false`, the lightweight access token and, for a web application, PKCE with `S256`, and a change of type (`client edit --type`) applies the same defaults; a client that already fails is reported (`still to fix`) and is not blocked for what it already fails. The lightweight token applies to every client, service included: access tokens are treated as opaque and validated by token introspection, the JWT drops the role claims (`realm_access`, `resource_access`) and most user claims (mappers marked "Add to lightweight access token" stay), and `web-origins` leaves the scopes, so `allowed-origins` disappears: read the consequences in [The hardening rules for clients](documentation/advanced/shell-rules.md#the-hardening-rules-for-clients), and switch a rule off with a reason in `shell.rules` if a client needs it.
- Shell hardening rules for the realm, built in and active for everybody: no `sslRequired: none`, brute force protection and default scopes of the realm without `offline_access` and `web-origins` (required); a `failureFactor` of at most 10, a password policy (12 characters, upper and lower case, digits, special characters, not the username or the email, history of 3), access tokens of at most 300 seconds, idle sessions of at most 1800 seconds and sessions of at most 36000 seconds, refresh token rotation, bounded offline sessions, safe `browserSecurityHeaders` (`xFrameOptions`, `frame-ancestors`, `max-age`), events and admin events recorded, no open registration and no duplicate emails (advice). `realm create` writes the values whose Keycloak default is not compliant (brute force protection, `failureFactor: 5`, the password policy, refresh token rotation, offline session lifespan, events, the default scopes of the realm); a key whose Keycloak default is compliant is neither written nor reported when missing. An existing realm is reported when it is opened, never blocked. A default that depends on another default (`failureFactor` once the brute force protection is on) is now proposed too, and a default whose `when` no longer holds once other defaults are proposed is withdrawn (an organisation rule using `absent` on a key a built-in rule defaults no longer proposes its default). See [The hardening rules for the realm](documentation/advanced/shell-rules.md#the-hardening-rules-for-the-realm).
- Documentation: [A hardened realm, end to end](documentation/advanced/shell-rules.md#a-hardened-realm-end-to-end) shows what `realm create` and `client create` write, what Keycloak holds after the import, and what `realm open` reports on a realm written by hand. The `realm open` wording of the rules page is corrected: findings are listed under `Rule findings:`, with `[required]` or `[advice]`.

## [7.0.0-rc.1] - 2026-12-02

First release candidate of 7.0.0.

Version 7.0.0 makes the import files the only source of truth, like `kubectl apply` with manifests: what the files declare is created or updated, and what they no longer declare is deleted, except users, technical resources of Keycloak and protected resources. Read the [migration guide](documentation/advanced/migration-7.md) and run a [dry run](documentation/advanced/ci-and-dry-run.md) before the first import with this version.

### Added

- Interactive shell with `run.operation=SHELL`: a guided editor for the realm definition files of a folder (`shell.root`). `realm create`, `realm open`, `realm show`, `realm format`, `client`, `role` and `group` commands (`create`, `edit`, `list`) and `variables list` ask questions with explained choices and write YAML or JSON files that import as they are, keeping comments and Mustache placeholders. Configuration rules (`rules list`) set defaults and refuse a change that introduces a failure; an organisation adds its own with `shell.rules` and switches a rule off with a reason. In a script, `shell.command` runs one command, `shell.realm` opens a realm first and `shell.script` runs a file of commands in one session. See [Interactive Shell](documentation/getting-started/shell-basics.md).
- Connected shell: `connect <target>`, `disconnect` and `target list` link the shell to a Keycloak declared in `kcc-targets.yaml` (in `shell.root`, no secret in the file: `KCC_<TARGET>_PASSWORD` / `KCC_<TARGET>_SECRET`, or asked without echo); `shell.target` connects before the first command. `realm dry-run` shows what importing the opened realm would change on the connected target, writing nothing; `realm import` shows the same changes and applies them once confirmed, or at once with `--apply`. Variables take their value from `--var name=value`, the session (in memory, forgotten when the realm or the target changes), `KCC_VAR_<name>`, the default value of the placeholder, or a question; a value is never shown. In script mode a dry run with pending changes ends with exit code `10` (a `shell.script` goes on, and ends with `10` when no command failed); Keycloak unreachable gives `3`, a refusal `4`. See [Interactive Shell](documentation/advanced/shell-connected-mode.md#targets).
- Connected shell: the confirmation of the first client, realm role, role of a client or group of a realm lists what the next import would delete on the target, from a dry run that writes nothing and uses only the values the session already knows; a script without `--declare-type` fails with that list, and with `--declare-type` prints it. Offline, the warning is unchanged. See [The first declaration on a connected target](documentation/reference/shell-commands.md#the-first-declaration-on-a-connected-target).
- Connected shell: `realm extract <realm>` writes a realm of the connected target to a new realm folder (`--folder`, the name of the realm by default; `--format yaml|json`, `yaml` by default), normalized against the reference realm of the version of the target and split by the standard layout, then opens it. Every secret becomes a placeholder (`{{shopSecret}}` for a client, `{{<alias>ClientSecret}}` for an identity provider, `{{smtpPassword}}`, `{{<component>BindCredential}}`) and no value is ever written or shown. The current secrets of the confidential clients are kept in the memory of the session, so only the secrets Keycloak never gives back are listed to give at import. `--with-users` adds the users, without credentials, leaving out the users from a directory and the service accounts. Right after an extraction, `realm dry-run` on the same target with those variables announces no change; a realm with a user profile of its own shows one change of its realm attributes until its first import. See [`realm extract`](documentation/reference/shell-commands.md#realm-extract-realm).
- Connected shell: the roles and clients the import never deletes (Keycloak's own clients and their roles, the default roles of the realm such as `offline_access` and `default-roles-<realm>`, the roles with a translated `${role_…}` description) come from the opened realm on the connected target, instead of the reference realm of the tool: `group create` and `group edit` offer them, marked `(Keycloak)`, the `group.defined-roles` rule accepts them and `role create` leaves out the clients Keycloak created. They are read once and kept until `connect`, `disconnect`, `realm open`, `realm create`, `realm extract` or an applied `realm import`. Any other role or client made by hand in the console is never offered; with a placeholder in the name of the realm, `default-roles-<realm>` is left out, as offline. Offline, or while the target has no such realm, the reference realm is used as before; when the target cannot be read, the shell falls back on it and says so once, without any value. See [Where the roles and clients of Keycloak come from](documentation/reference/shell-commands.md#where-the-roles-and-clients-of-keycloak-come-from).
- Connected shell: `client diff <clientId>`, `role diff <name> [--client <clientId>]`, `group diff <path>` and `realm diff` compare an element of the opened realm with the same element on the connected target, writing nothing: what Keycloak has that the files do not, what the files have that Keycloak does not, what differs, and what is not compared, each key written as in the files. A default written in the files is not reported missing, nor the scopes a client has from the default scopes the realm writes; the lists Keycloak keeps without order and the lists of named objects are compared without order, and an object Keycloak keeps on its own (a built-in flow) is left out. Secrets are never compared nor shown, and a key whose variable has no value is not compared; the variables come from `--var`, the session, `KCC_VAR_<name>` or their default, with no question and nothing remembered. Exit code `0` when the comparison is made, `2` when the element is only in the files or only on the target. See [Comparing with the target](documentation/reference/shell-commands.md#comparing-with-the-target).
- The secrets Keycloak hides (it answers `**********`: SMTP password, secret of an identity provider, bind credential of an LDAP user storage, any other masked entry of an identity provider or component `config`) are not compared: such a value alone is no change, so importing the same files twice changes nothing, and an update for another reason still sends the value of the files. The dry run notes each one the files declare, on its own line and in the JSON report (`notCompared`), without its value and without counting it as a pending change. See [Secrets Keycloak hides](documentation/advanced/ci-and-dry-run.md#secrets-keycloak-hides).
- Dry run with `import.dry-run=true`: the import is compared with Keycloak, clean phase included, and the changes it would make are reported by realm (creations, updates with their changed fields, deletions) without applying anything. Text or JSON report (`import.dry-run-format`), optionally written to a file (`import.dry-run-report-file`); field values are never shown. Exit code `10` when changes are pending, `0` otherwise. See [Dry Run](documentation/advanced/ci-and-dry-run.md).
- Mustache templating with `import.mustache.enabled` and `import.mustache.variables.*` (command line arguments, environment variables or configuration files). `{{name}}` is replaced by the value, `{{name:default}}` falls back to a default value, and `{{{name}}}` inserts a value as it is. A variable neither defined nor given a default fails the import, with the name of the variable, the file and the line. A variable not given as `import.mustache.variables.<name>` is read from the environment variable `KCC_VAR_<name>` (the name as written, capitals included, and no other environment variable), before its default value. Values are escaped as the content of a double-quoted JSON or YAML string; HTML is not escaped. See [Templating with Mustache](documentation/advanced/templating.md).
- A `protectedResources` rule can be restricted to one resource type with the optional `type` field (`CLIENT`, `REALM_ROLE`, `GROUP`...). Rules without `type` protect every type. See [Protected Resources](documentation/advanced/protected-resources.md).
- Distinct exit codes per kind of failure: invalid configuration `2`, Keycloak unavailable `3`, Keycloak refused `4`, instead of `1` for every failure. Failures are logged once and reported through the exit code, also with debug logging. See [Exit Codes](documentation/reference/exit-codes.md).
- Reference realm of Keycloak `26.5.3` for the normalization.
- Complete user documentation in the `documentation` folder: guides, concepts, configuration reference, examples, advanced topics and technical reference, including a [migration guide](documentation/advanced/migration-7.md).

### Changed

- **BREAKING**: A single cleanup rule replaces the per-type managed modes and the remote state. For each realm, a resource type declared by at least one import file (key present, even with an empty list) is cleaned: every resource of that type that no file declares is deleted, and inside a declared resource what it omits is removed too (role mappings of a group, roles of a scope mapping, texts of a message bundle locale). A type absent from all files is not touched. Three guarantees are fixed, with no option: users are never deleted; technical resources created by Keycloak (built-in clients, roles, client scopes, flows, required actions, key providers...) are never deleted; resources matched by the `protectedResources` rules of the files are never deleted. A component that declares no sub-component keeps its own (such as the mappers of an LDAP user storage), and a client allowing remote resource management (`allowRemoteResourceManagement`, the Keycloak default) keeps the authorization resources the files do not declare, except the `Default Resource`. See [Managed Resources](documentation/getting-started/how-it-works.md).
- **BREAKING**: Every import compares every file with Keycloak: a change made by hand in Keycloak, on something the files declare, is undone by the next import. The realm attributes where former versions kept their state and checksums (`io.github.doriangrelu.keycloak.config.*`) are removed by the next import.
- **BREAKING**: Every file is read, rendered and parsed before anything is changed in Keycloak: an invalid file changes nothing.
- **BREAKING**: When several files of a realm define the same resource (role, group, client, default client scopes, default groups...) with different content, the import is rejected (exit code `2`) instead of the last file winning.
- **BREAKING**: The import runs on a reconciliation engine: each resource type is compared with Keycloak, created, updated, then cleaned once every file of the realm is applied. The realm is only updated when a declared setting changed, and settings an import omits keep their value. The error messages are unchanged; failures caused by the configuration exit with code `2`.
- **BREAKING**: An invalid regular expression in `protectedResources` fails the import when the files are read (exit code `2`). A rule without `rule` compares by equality; a rule without `matcher` is rejected.
- **BREAKING**: Normalization (`run.operation=NORMALIZE`) compares the export with the reference realm of the Keycloak version through the business objects of the import. The normalized files are smaller and can differ from the previous ones: a client keeps only its values that differ from its own reference (default clients) or from a client with default values (new clients); client attributes are compared one by one; roles lose their `containerId`; built-in flows that changed are kept; user federation and other components are kept, with all their sub-components, except key providers and the user profile; a group is kept with the whole tree of its top-level group. See [Normalization](documentation/advanced/normalization.md).
- Normalization uses the closest reference realm when there is none for the version of an export, instead of failing: the greatest lower version of the same major version, else the lowest greater one of the same major version, else the greatest lower one. `normalization.fallback-version` still takes precedence.
- The `keycloak-config-cli` and `kcc` logging groups cover the import use case, the command line and the Keycloak client.
- Internal: hexagonal architecture (domain, application, infrastructure) checked by ArchUnit; Javers, commons-codec, commons-text and Spring Security are no longer dependencies.

### Removed

- **BREAKING**: The per-type managed modes (`import.managed.*`). See the cleanup rule above.
- **BREAKING**: The remote state (`import.remote-state.enabled`, `import.remote-state.encryption-key`, `import.remote-state.encryption-salt`).
- **BREAKING**: The checksum cache (`import.cache.enabled`, `import.cache.key`, `import.behaviors.checksum-with-cache-key`, `import.behaviors.checksum-changed`).
- **BREAKING**: The parallel import (`import.parallel`): changes are applied one at a time, in the order of their dependencies.
- **BREAKING**: The `$(...)` variable substitution (`import.var-substitution.*` and its `env:`, `sys:`, `file:` lookups): use Mustache templating.
- A configuration that still sets one of these properties fails at startup with exit code `2`, since unknown `import.*` properties are rejected.

### Fixed

- Normalization (`run.operation=NORMALIZE` and `realm extract`): the default role of the reference realm is named after the realm like Keycloak does (`default-roles-<realm>`, lower case), so a realm that kept it no longer gets the false warning that its default role was deleted. The written output changes too: an unchanged `default-roles-<realm>` (26.5.3 exports, through NORMALIZE or `realm extract`) is no longer written, since it now matches the reference. A realm name with capitals is lower-cased in that role name for every reference version, like Keycloak does.
- `import.files.excludes` and `normalization.files.excludes` now apply on Windows: the patterns were matched against paths with backslashes and a drive letter, and never matched.
- Re-running an unchanged import no longer deletes its clients, roles and groups.
- A client a file only gives by name is no longer deleted by the clean phase of the run that creates it.
- A recreated authentication flow keeps its id, and clients overriding a binding with it are bound to it again instead of to a deleted id.
- Authentication flow binding overrides removed from the import are cleared in Keycloak again.
- A file declaring neither client profiles nor client policies no longer resets those of the realm.
- The `admin-permissions` client is skipped during import and clean phase when the fine-grained admin permissions of version 2 are active; only the `*-realm` clients of the `master` realm are spared among the realm administration clients.
- Normalizing an export of the master realm no longer fails on its clients without protocol.
- A client scope written without `protocol` is created as `openid-connect`, as Keycloak creates it, instead of failing the import with HTTP 400 ("Unexpected protocol"). A protocol mapper written without `protocol`, in a client scope or a client, takes the protocol of its owner, instead of failing the import (HTTP 500, then 409 "Duplicate resource" on the next runs for a client). An existing client scope or mapper keeps its protocol.
- Shell: a client that does not write `directAccessGrantsEnabled` is no longer considered to allow the password grant, as Keycloak's default is `false`. A client that writes no flow key is now a `web-application` for the rules and `client list` (it was `custom`), and `client create` or `client edit` with `--type web-application` no longer adds `directAccessGrantsEnabled: false` to a client that does not write it.
- Normalization keeps every scope mapping held by a client (`scopeMappings` entries with `client` instead of `clientScope`): only one of them was kept.

## [6.4.1] - 2026-01-28

### Added

- Enhance contributing guidelines and README for clarity and community engagement [#1340](https://github.com/adorsys/keycloak-config-cli/issues/1340)

### Fixed

- Fix password policy violations gracefully during user import [#1112](https://github.com/adorsys/keycloak-config-cli/issues/1112)
- fix issue FGAP returns 501 Not implemented for keycloak-26.2.0+ [#1305](https://github.com/adorsys/keycloak-config-cli/issues/1305)
- Fix 403 Forbidden errors in CI/CD for Keycloak 26.x [#1307](https://github.com/adorsys/keycloak-config-cli/issues/1307)

## [6.4.0] - 2025-02-21

### Added

- Allow a user's username to be updated through the config [#810](https://github.com/adorsys/keycloak-config-cli/issues/810)

## [6.3.0] - 2025-02-03

### Added

- Improve error logging for Keycloak responses  [1270](https://github.com/adorsys/keycloak-config-cli/issues/1270)

### Fixed

- Fix high level CVE (CVE-2024-38807)

### Fixed

- fix chart publish failure

### Added

- added migration guide for keycloak 25.0.1 [#1072](https://github.com/adorsys/keycloak-config-cli/issues/1072)

### Fixed

- Fix Service Account User always triggers UPDATE USER event [#878](https://github.com/adorsys/keycloak-config-cli/issues/878)

### Added

- Publish charts with github pages [#941](https://github.com/adorsys/keycloak-config-cli/issues/941)
- Support for Keycloak 26.1
- Ignore unknown json properties from newer Keycloak versions  [#1265](https://github.com/adorsys/keycloak-config-cli/issues/1265)

### Fixed

- Fix Initial Credentials Causes Update [819](https://github.com/adorsys/keycloak-config-cli/issues/819)

## [6.2.1] - 2024-12-05

### Fixed

- Fix ci failure actions/upload-artifact@v4 new public artifacts are no longer accessible

## [6.2.0] - 2024-12-03

### Fix Fails to delete authentication flow when it's referenced as an IdP [#868](https://github.com/adorsys/keycloak-config-cli/issues/868)
-

## Fixed

- otpPolicyAlgorithm ignored during import [#847](https://github.com/adorsys/keycloak-config-cli/issues/847)

### Added

- Added Navigation in the readme [#1187](https://github.com/adorsys/keycloak-config-cli/issues/1187)

### Added

- Improve documentation of managed resources, particularly user federations [#826](https://github.com/adorsys/keycloak-config-cli/issues/826)

- Added Navigation in the readme [#1099](https://github.com/adorsys/keycloak-config-cli/issues/1099)

### Added

- improved logging for realm retrieval errors [#1010](https://github.com/adorsys/keycloak-config-cli/issues/1010)

### Fixed

- Fix required action import handling for no-delete option [#834](https://github.com/adorsys/keycloak-config-cli/issues/834)

### Fixed

- Fix to manage Remote state import for clientscopes and scopeMappings [#1012](https://github.com/adorsys/keycloak-config-cli/issues/1012)

### Fixed

- Fixed to delete protocol mappers if not in the import[#746](https://github.com/orgs/adorsys/projects/5/views/1?pane=issue&itemId=80856370&issue=adorsys%7Ckeycloak-config-cli%7C746)

### Fixed

- Allow environment variables from existing secrets [#822](https://github.com/adorsys/keycloak-config-cli/issues/822)

### Fixed

- Fix versioning in artifact to contain the correct keycloak version [#1097](https://github.com/adorsys/keycloak-config-cli/issues/1097)

- Updated CI to use Keycloak 26.0.5

### Fixed

- Allow executions of same provider with different configurations in Sub-Auth-Flows
- Fix enabling a realm clears the value of eventsExpiration
- Display names and icon URIs of authorization scopes are now imported alongside scope name

## [6.1.11] - 2024-10-14

- Fix env.JAVA_HOME test failures by ensuring env is set before build

## [6.1.10] - 2024-10-04

- Fixed securityContext entries in job template


- Added support for User Profile Setting: `unmanagedAttributePolicy`

- Crash after inserting more than 100 roles in realm-management authorization
  [#1090](/adorsys/keycloak-config-cli/issues/1090):

- NPE when using custom policy in AuthorizationPolicy [#1095](/adorsys/keycloak-config-cli/issues/1095):

- Fix Keycloak startup issue with admin-fine-grained-authz feature flag

## [6.1.7] - 2024-09-30

## [6.1.6] - 2024-07-26

## [6.1.5] - 2024-06-27

## [6.1.3] - 2024-06-27

## [6.1.2] - 2024-06-27

## [6.1.1] - 2024-06-27

## [6.1.0] - 2024-06-26

- Updated CI to use Keycloak 25.0.1
- Identity Providers are now updated using the name of policies, scopes and resources

### Added

- Alias docker tags without Keycloak minor/patch version

### Fixed

- Importing more than 10 subgroups into a realm

## [6.0.2] - 2024-06-17

- Restored versioning

## [6.0.1] - 2024-06-12

## [6.0.0] - 2024-06-10

- Changed Java target version and temurin to 21
- Several dependency updates
- Reassured compatibility with 19.0.3-legacy
- Updated CI to use Keycloak 24.0.5

### Breaking

- Upgrade to Spring Boot 3
    - This affects the capability of the path matcher

- Added option to calculate checksum for each import file ([#1015](https://github.com/adorsys/keycloak-config-cli/issues/1015))

## [5.12.0] - 2024-03-28

- Added support for managing message bundles

## [5.11.1] - 2024-03-12

- fixed github actions workflow permissions

## [5.11.0] - 2024-03-12

- Updated CI to use Keycloak 24.0.1
- Updated CI to use Keycloak 23.0.7
- Changed briefRepresentation from false to true (mistakenly considered full: [#25096](https://github.com/keycloak/keycloak/issues/25096))
    - Removes compatibility of Versions 23.0.0, 23.0.1, 23.0.2 and 23.0.3
- Using getGroupByPath again after being fixed ([#25111](https://github.com/keycloak/keycloak/issues/25111))

### Fixed

- Corrected name of CLI option `--import.files.locations` in docs

### Fixed

- The client policies in the configuration are applied during client import and configuration.

## [5.10.0] - 2023-12-12

- Updated CI to use Keycloak 23.0.1
- Added correct spelling of "authenticatorFlow" in all import files
- Treating default-roles-${realm} as default role even with changed description
- Supporting new group handling, also loading sub groups manually
- Supporting new user profile configuration (UPConfig)
- Removed deprecated authenticator "registration-profile-action" from tests
- Extended maven-replacer-plugin with breaking changes
- Using util classes as replacement strategy for breaking changes (GroupUtil, SubGroupUtil)

## [5.9.0] - 2023-10-13

- Updated CI to use Keycloak 22.0.4

### Added

- Support for managing `Client Authorization Policies` like other resources by configuring `import.managed.client-authorization-policies=<full|no-delete>`. This prevents deletion of remote managed policies.
- Support for managing `Client Authorization Scopes` like other resources by configuring `import.managed.client-authorization-scopes=<full|no-delete>`. This prevents deletion of remote managed scopes.

### Changed

- Fix issue [#907](/adorsys/keycloak-config-cli/issues/907):
    - add missing dependency jakarta.xml.bind-api
    - lower logstash version from 7.4 to 7.2: 7.2 is the last version to support logback 1.2, which is the version required for Spring and other components used here

## [5.8.0] - 2023-07-14

### Added

- Support for Keycloak 22

### Changed

- Migrated from Java EE to Jakarta EE
- Migrated imports of javax packages to jakarta packages
- Upgraded Spring Boot to 2.7.13

## [5.7.0] - 2023-07-14

### Changed

- Refactored support for user profile updates
- Attribute groups are now allowed in the `userProfile` property in json import. The format to import User Declarative Profile attributes (and attribute groups) has slightly changed. To migrate to the new format:
    - transform the `userProfile` property to a JSON object with two properties: `attributes` and `groups`
    - copy the JSON array of the old `userProfile` property to the new `userProfile.attributes` property
    - create a new JSON array for the `userProfile.groups` property (containing the attribute groups definitions)
    - in the end, the `userProfile` property should match the content of the "JSON editor" tab in the "Realm settings > User profile" page from the Keycloak admin console
- Add support for managing client-policies

## [5.6.1] - 2023-03-05

## [5.6.0] - 2023-03-05

### Added

- Added support for keycloak 21

### Changed

- Upgraded to latest keycloak 20 bugfix version

### Fixed

- Consider all authentication subflows during updates.

## [5.5.0] - 2022-11-12

### Added

- Added support for keycloak 20
- Realm export scripts now use the new kc.sh export command

### Removed

- Support for Keycloak 16

## [5.4.0] - 2022-11-07

### Added

- Added latest Keycloak 19.0.3 library
- Added support for managing user profiles

## [5.3.1] - 2022-08-02

### Added

- Added latest Keycloak 19.0.1 library

## [5.3.0] - 2022-07-28

### Added

- Support for Keycloak 19

### Removed

- Support for Keycloak 15

## [5.2.2] - 2022-07-25

### Added

- Added latest Keycloak 18.0.2 library

### Fixed

We now also consider auth flows referenced by post-broker login flow Identity Provider configurations for flow in-use checks.

## [5.2.1] - 2022-06-20

### Added

- Added latest Keycloak 18.0.1 library

## [5.2.0] - 2022-05-06

### Added

- Added Keycloak 18 support

## [5.1.0] - 2022-04-08

### Added

- Dump realm configuration on trace log level

## [5.0.0] - 2022-03-25

### Notes

A lot of import properties are added over the years. this major release of keycloak will reorder all properties. You will find a translation table below.

### Added

- Support for managing fine-grained authorization rules with placeholders to reference identity providers by alias, realm role by name and groups by full path

### Changed

- Docker base images changed from `openjdk` to `eclipse-temurin`
- Refactored import properties.
    - `import.force=true` -> `import.cache.enabled=false`
    - `import.cache-key` -> `import.cache.key`
    - `import.path` -> `import.files.locations`
    - `import.hidden-files` -> `import.files.include-hidden-files`
    - `import.exclude` -> `import.files.excludes`
    - `import.file-type` -> removed
    - `import.state` -> `import.remote-state.enabled`
    - `import.state-encryption-key` -> `import.remote-state.encryption-key`
    - `import.state-encryption-salt` -> `import.remote-state.encryption-salt`
    - `import.var-substitution` -> `import.var-substitution.enabled`
    - `import.var-substitution-in-variables` -> `import.var-substitution.nested`
    - `import.var-substitution-undefined-throws-exceptions` -> `import.var-substitution.undefined-is-error`
    - `import.var-substitution-prefix` -> `import.var-substitution.prefix`
    - `import.var-substitution-suffix` -> `import.var-substitution.suffix`
    - `import.remove-default-role-from-user` -> `import.behaviors.remove-default-role-from-user`
    - `import.skip-attributes-for-federated-user` -> `import.behaviors.skip-attributes-for-federated-user`
    - `import.sync-user-federation` -> `import.behaviors.sync-user-federation`
- Changed loading of directories
    - `path/to/dir` -> `path/to/dir/*`
- Changed loading of zip files
    - `path/to/file.zip` -> `zip:file:path/to/file.zip!**/*`

### Fixed

- import path contains `..`

### Removed

- Java 8 Support
- `customImport` property in json import.
- Directory import. Use `dir/*` instead `dir/`
- Support for zip files from http locations
- `import.file-type`. Import files will always be parsed with YAML parser. JSON files are YAML compatible.

## [4.9.0] - 2022-03-21

### Added

- Support for managing fine-grained authorization rules with placeholders to reference identity providers by alias, realm role by name and groups by full path

### Changes

- Remove `v` prefix docker image tags.

## [4.8.1] - 2022-03-09

### Fixed

- Docker Image for Keycloak 14, 15, 16 contains the version for Keycloak 17

## [4.8.0] - 2022-03-06

### Added

- Support for managing `Client Authorization Resources` like other resources by configuring `import.managed.client-authorization-resources=<full|no-delete>`. This prevents deletion of remote managed resources.
- Support for managing fine granted authorization rules with placeholders to reference clients by client id.

### Changes

- Compile keycloak-config-cli inside docker build to avoid the requirement to run maven before

### Fixed

- Manage  `Client Authorization` without define a `clientId` in import realm.

## [4.7.0] - 2022-02-14

### Added

- Added Keycloak 17 support, drop Keycloak 13 support
- Allow spring boot properties in string substitution.
- Supports YAML anchors in realm import file

### Fixed

- 404 not found, if roles have nested composites

## [4.6.1] - 2022-01-17

### Fixed

- NoClassDefFoundError: org/apache/commons/lang3/StringUtils if IMPORT_VARSUBSTITUTION=true

## [4.6.0] - 2022-01-16

### Added

- Support logout with confidential client if grant_type=password is used.
- Make read and connect timeout of Resteasy client configurable (defaults stay the same as before)

### Changes

- Add `--import.validate` flag to disable pre validation checks inside keycloak-config-cli.
- Change maven wrapper to official one (https://maven.apache.org/wrapper/)

### Fixed

- Skip logout if grant_type=client_credentials is used

## [4.5.0] - 2021-12-19

### Added

- Added Keycloak 16 support, drop Keycloak 12 support
- Support for multiple realm definitions inside one YAML file.
- Workaround for creating client authorization resources, if a username is defined an owner through `owner.name`. Keycloak [excepts](https://github.com/keycloak/keycloak/blob/bfce612641a70e106b20b136431f0e4046b5c37f/server-spi-private/src/main/java/org/keycloak/models/utils/RepresentationToModel.java#L2647-L2649) `owner.id` here instead `owner.name`. See [#589](https://github.com/adorsys/keycloak-config-cli/pull/589)

## [4.4.0] - 2021-12-04

### Added

- Cookie Management for http client to support clustered environments with cookie based sticky sessions
- Raise an exception, if authenticator is defined for a basic-flow execution
- Support for managing `Client Scope Mappings` like other resources by configuring `import.managed.client-scope-mapping=<full|no-delete>`.
- Configuration profile for RedHat's maven repository to fetch RH SSO compatible keycloak versions

### Changes

- Use java 17 as default and use docker image `openjdk:17-slim`

### Fixed

- Stale client level roles assignment on a user, if the client is not present in the `clientRoles` JSON object in the config file.
  The Keycloak default client roles (e.g. realm-management) will remain untouched though.

## [4.3.0] - 2021-09-28

### Added

- Docker Images for arm64
- Managed realm level `defaultDefaultClientScopes` and `defaultOptionalClientScopes`

### Changes

- Introduce maven wrapper (`./mvnw`) to easy access maven for non developers

## [4.2.0] - 2021-08-09

### Added

- Support initial user password (only set doing user creation). See [docs/FEATURE.md](docs/FEATURES.md) for more information.
- Flag `import.skip-attributes-for-federated-user` to set user attributes to `null` for federated users. Defaults to `false`.
- Validate composite client roles

### Fixed

- Update subComponents if config of parent is equal

## [4.1.0] - 2021-07-31

### Added

- Keycloak 15 support
- Print a warning if local keycloak-config-cli and keycloak are incompatible.
- Terminate admin-cli session through `logout` REST endpoint

### Fixed

- Realm attributes in configuration file overwrite the realm's state when the realm is updated.
- Custom realm attributes not updatable.

### Removed

- Keycloak 11 support

## [4.0.1] - 2021-06-19

### Changed

- Set `import.var-substitution-prefix=$(` and `import.var-substitution-suffix=)` as default to prevent incompatibility with keycloak variables. This
  change forgotten in release 4.0.0.

## [4.0.0] - 2021-06-18

### Breaking

- New keycloak support policy: keycloak-config-cli will officially support the 4 latest keycloak versions. In the future, if a new keycloak version is
  out, the oldest version will be removed without bump the major version of keycloak-config-cli
- New defaults: `import.var-substitution-prefix=$(` and `import.var-substitution-suffix=)` to prevent incompatibility with keycloak variables.
  TL;DR: If you import file containers variables like `${env:USERNAME}`, you have to replace them with `$(env:USERNAME)`.

### Added

- JSON logging
- Support Keycloak 14
- User federation can be automatically synchronized with `import.sync-user-federation` set to `true`
- New flag `import.remove-default-role-from-user`. Default to `false`.
  Keycloak 13 attach a default role named `default-role-$REALM` that contains some defaults from any user.
  Previously keycloak-config-cli remove that default role, if the role not defined inside the import json.
  The flag prevents keycloak-config-cli from exclude `default-roles-$REALM` from removal logic. This results that it's not longer possible to explicit
  remove the role from a user, if this flag set to `true`.

### Fixed

- Exclude `default-roles-$REALM` from user realm role removal

### Removed

- Support Keycloak 9
- Support Keycloak 10

## [3.4.0] - 2021-05-12

### Added

- Support for Keycloak 13
  _Note_: If you get an error like `client already exists` or `java.lang.IllegalStateException: Session/EntityManager is closed`, it's not an error in keycloak-config-cli. See https://issues.redhat.com/browse/KEYCLOAK-18035
- Define custom var substitution prefix and suffix through `import.var-substitution-prefix` and `import.var-substitution-suffix`.
  This prevents conflicts with keycloak builtin variables.
  Default to `${` and `}` and will be changed to `$(` and `)`. in keycloak-config-cli 4.0.
- News image tag call `edge-build` that compile keycloak-config-cli run runtime. This useful to run keycloak-config-cli against unsupported keycloak versions.
- Keycloak images additionally pushed to quay.io

### Fixed

- Versions specific images of keycloak-config-cli are not exists with keycloak version variations.

## [3.3.1] - 2021-05-04

### Fixed

- 409 Conflict on importing client role that already exists but not in state.

## [3.3.0] - 2021-04-24

### Added

- Do not reset eventsEnable if missing in import
- Client secrets mapping on the client scopes with the `clientScopeMappings`.

### Fixed

- Undetermined treatment of a client without the client id specified.
- Provisioning of a client with service account enabled when the `registrationEmailAsUsername` flag for the realm is set to `true`.

## [3.2.0] - 2021-03-12

### Added

- Support for `defaultGroups`

### Changed

- Using adoptopenjdk/openjdk11:alpine-jre as base image instead openjdk to reduce image footprint and vulnerabilities.

## [3.1.3] - 2021-03-08

### Fixed

- Add `v` prefix to docker images (restore breaking change)

## [3.1.2] - 2021-03-08

### Fixed

- Docker builds inside release pipeline
- 400 Bad Request while deleting a used client scope

## [3.1.1] - 2021-03-07

### Changed

- Bump keycloak from 12.0.3 to 12.0.4

### Fixed

- Forbidden error while create a new realm with a keycloak service account.
- Do not try to remove effective user roles

## [3.1.0] - 2021-02-18

### Added

- `wget` inside docker container
- If `keycloak.grant-type` is set to `client_credentials` the tool can use client_id and client_secret for obtaining its OAuth tokens (
  default: `password`)
- The `keycloak.client-secret` can now be set for confidential OAuth clients (and it's required for the `client_credentials` flow together with
  an `keycloak.client-id` referring an OAuth client which supports the client_credentials OAuth flow).
- import.path accepts now zip files and remote locations (http)

### Changed

- Default development branch renamed from `master` to `main`
- The docker tag `master` has been renamed to `edge`
- Bump keycloak from 12.0.2 to 12.0.3

### Fixed

- Cleanup old authenticator configs
- Ordering and execution flow authentication config if multiple execution have the same authenticator.

## [3.0.0] - 2021-01-20

### Breaking

- keycloak-config-cli does not auto append `/auth/` to the keycloak path.
- Role and Clients are `fully managed` now. See: [docs/MANAGED.md](docs/MANAGED.md). _Take care while upgrade exist keycloak instances_. This upgrade should be tested carefully on existing instances. If `import.state` is enabled, only roles and clients created by keycloak-config-cli will be deleted. Set `--import.managed.role=no-delete` and `--import.managed.client=no-delete` will restore the keycloak-config-cli v2.x behavior.

### Added

- Support for Keycloak 12.0.1

### Changed

- Set `import.managed.role` and `import.managed.client` to `full` as default
- Remove experimental native builds
- Update to Resteasy to 4.5.8.Final

### Fixed

### Removed

- Support for Keycloak 8
- Auto append `/auth/` url

## [2.6.3] - 2020-12-09

### Changed

- Update Spring Boot to 2.4.0

### Fixed

- On client import `defaultClientScopes` and `optionalClientScopes` are ignored on existing clients.
- Prevent 409 Conflict error with users if "email as username" is enabled

## [2.6.2] - 2020-11-18

### Fixed

- On client import `defaultClientScopes` and `optionalClientScopes` are ignored if referenced scope does not exist before import.

## [2.6.1] - 2020-11-17

### Fixed

- Pipeline related error inside release
  process. [GitHub Blog](https://github.blog/changelog/2020-10-01-github-actions-deprecating-set-env-and-add-path-commands/)

## [2.6.0] - 2020-11-17

### Added

- If `import.state-encryption-key` is set, the state will be stored in encrypted format.
- If 'import.var-substitution-in-variables' is set to false var substitution in variables is disabled (default: true)
- If 'import.var-substitution-undefined-throws-exceptions' is set to false unknown variables will be ignored (default: true)

### Changed

- Pre validate client with authorization settings
- Update to Keycloak 11.0.3

### Fixed

- Calculate import checksum after variable substitution
- Ignore the id from imports for builtin flows and identityProviderMappers if resource already exists
- Fix [KEYCLOAK-16082](https://issues.redhat.com/browse/KEYCLOAK-16082)
- Can't manage user membership of subgroups

## [2.5.0] - 2020-10-19

### Added

- Roles are fully managed now and could be deleted if absent from import (disabled by default)
- Clients are fully managed now and could be deleted if absent from import (disabled by default)
- client scope mapping can be managed through keycloak-config-cli

### Changed

- **DEPRECATION:** Auto append `/auth` in server url.

### Fixed

- Required action providerId and alias can be different now
- ProviderId of required actions can be updated now

## [2.4.0] - 2020-10-05

### Added

- Builds are now reproducible.
- Provide checksums of prebuild artifacts.
- `import.var-substitution=true` to enable substitution of environment variables or system properties. (default: false)
- Multiple file formats could be detected by file ending
- HTTP Proxies now supported. Use `-Dhttp.proxyHost` and `-Dhttp.proxyHost` to specify proxy settings.

### Fixed

- On directory import, the order of files is consistent now. (default ordered)
- Allow custom sub paths of keycloak.

## [2.3.0] - 2020-09-22

### Added

- Allow loading Presentations (like RealmRepresentation) externally.
  See [docs](https://github.com/adorsys/keycloak-config-cli/blob/main/contrib/custom-representations/README.md) for more information.
- Update flow descriptions form builtin flows

### Changed

- Update to Keycloak 11.0.2
- Update to Resteasy to 3.13.1.Final

### Fixed

- Fix update `authenticationFlowBindingOverrides` on clients [issue-170](https://github.com/adorsys/keycloak-config-cli/issues/170)
- Fix creation clientScopes with protocolMappers [issue-183](https://github.com/adorsys/keycloak-config-cli/issues/183)
- Fix could not update default clientScopes with protocolMappers [issue-183](https://github.com/adorsys/keycloak-config-cli/issues/183)

## [2.2.0] - 2020-08-07

### Added

- Add support for clients with fine-grained authorization

## [2.1.0] - 2020-07-23

### Added

- Keycloak 11 support

### Changed

- Implement checkstyle to ensure consistent coding style.

### Fixed

- Subflow requirement forced to ‘DISABLED’ when importing multiple subflows

## [2.0.2] - 2020-07-15

### Fixed

- Realm creation with an idp and custom auth flow results into a 500 HTTP error

## [2.0.1] - 2020-07-09

### Fixed

- Incorrect Docker entrypoint. Thanks to jBouyoud.

## [2.0.0] - 2020-07-05

### Breaking

- The availability check in docker images based on a shell script. The functionality moved into the application now.
- The availability check is disabled by default and can be re-enabled with `keycloak.availability-check.enabled=true`.
- `import.file` is removed. Use `import.path` instead for files and directories.
- `keycloak.migrationKey` is removed. Use `import.cache-key` instead.
- `keycloak.realm` is removed. Use `import.login-realm` to define the realm to login.
- If you have defined requiredActions, components, authentications flows or subcomponents in your realm configure, make sure you have defined all in
  your json files. All not defined actions will remove now by keycloak-config-cli unless `import.state=true` is set (default).
  See: [docs/MANAGED.md](docs/MANAGED.md)

### Added

- Create, Update, Delete IdentityProviderMappers
- Support for only updating changed IdentityProviders
- Support for managed IdentityProviders
- Manage group membership of users
- Parallel import (only some resources are supported. To enable use `--import.parallel=true`)
- Don't update client if not changed
- Don't update components config if not changed
- Don't update realm role if not changed
- Added Helm Chart
- Support yaml as configuration import format. (`--import.file-type=yaml`)
- In some situations if Keycloak gives 400 HTTP error, pass error message from keycloak to log.
- Allow updating builtin flows and executions (keycloak allows to change some properties)
- Remove authentications config from keycloak if not defined in realm
- PMD for static source code analysis
- _Experimental_ GraalVM support. Run keycloak-config-cli without Java!
- Throw errors on unknown properties in config files
- Add, update and remove clientScopes (thanks @spahrson)
- Remove required actions if they not defined in import json.
- Remove components if they not defined in import json.
- Remove subcomponents if they not defined in import json.
- Remove authentication flows if they not defined in import json.
- Control behavior of purging ressource via `import.manage.<type>` property. See: [docs/MANAGED.md](docs/MANAGED.md)
- State management for `requriedActions`, `clients`, `components`

### Changed

- Handle exit code in a spring native way.
- Improve error handling if keycloak returns a non 2xx http error
- The availability check in docker images is off by default. Re-enable with `keycloak.availability-check.enabled`.
- `WAIT_TIME_IN_SECONDS` is replaced by `keycloak.availability-check.timeout`.
- Set user to 1001 in Dockerfile
- Bump Keycloak from 8.0.1 to 8.0.2
- Define jackson version in pom.xml to avoid incompatibilities between `jackson-bom` and `keycloak-config-cli` dependencies.
- Reduce docker image size
- Bump SpringBoot from 2.2.7 to 2.3.1
- Bump keycloak from 10.0.0 to 10.0.2
- Used keycloak parent pom instead manage versions of 3rd party libs
- Add experimental profile for spring native builds
- Human friendly error messages instead stack traces if log level is not debug.
- SHA2 instead SHA3 is now used for config checksums
- Rename `keycloak.migrationKey` to `import.cache-key` instead.
- Rename `keycloak.realm` to `import.login-realm` instead.

### Fixed

- Fix import crash if last import crashed while a temporary flow was used.
- Do not delete authenticatorConfigs from builtin flows
- Don't update client if protocolMappers are not changed
- Don't update clientScope if protocolMappers are not changed
- Don't update groups config if subGroups are not changed
- Authentication configs in non-top-level flow are not created.
- Updating `protocolMappers` on `clients`

### Removed

- `import.file` parameter

## [1.4.0] - 2020-04-30

### Added

- AuthenticatorConfig support (thanks @JanisPlots)
- Keycloak 10 support

### Changed

- Bump keycloak 9.0.3

### Fixed

- Fix spotbugs and sonar findings

## [1.3.1] - 2020-04-02

### Changed

- Bump Spring Boot version to 2.2.5
- Bump maven-javadoc-plugin from 3.1.1 to 3.2.0

### Fixed

- Use username filter for updating users, too.

## [1.3.0] - 2020-03-27

### Added

- Add and update groups
- Update composites in roles

### Changed

- Add copyright header to all java classes
- Bump Keycloak to 9.0.2

## [1.2.0] - 2020-03-15

### Added

- Implement migrationKey property for different config files per realm
- Implement identity providers

### Changed

- Add @SuppressWarnings("unchecked")
- Migrate to maven single module
- Use TestContainers

### Fixed

- Correct username on import

## [1.1.2] - 2020-02-25

### Changed

- Use Java 8 inside container again

## [1.1.1] - 2020-02-25

### Fixed

- Re-add Keycloak 8

## 1.1.0 - 2020-02-25

### Added

- Keycloak 9 support

### Changed

- Use Java 11 inside container
- Bump hibernate-validator from 6.0.13.Final to 6.1.0.Final

<!-- @formatter:off -->

[Unreleased]: https://github.com/adorsys/keycloak-config-cli/compare/v6.4.1...HEAD
[6.4.1]: https://github.com/adorsys/keycloak-config-cli/compare/v6.4.0...v6.4.1
[6.4.0]: https://github.com/adorsys/keycloak-config-cli/compare/v6.3.0...v6.4.0
[6.3.0]: https://github.com/adorsys/keycloak-config-cli/compare/v6.2.1...v6.3.0
[6.2.1]: https://github.com/adorsys/keycloak-config-cli/compare/v6.2.0...v6.2.1
[6.2.0]: https://github.com/adorsys/keycloak-config-cli/compare/vFixed...v6.2.0
[Fixed]: https://github.com/adorsys/keycloak-config-cli/compare/v6.1.11...vFixed
[6.1.11]: https://github.com/adorsys/keycloak-config-cli/compare/v6.1.10...v6.1.11
[6.1.10]: https://github.com/adorsys/keycloak-config-cli/compare/v6.1.7...v6.1.10
[6.1.7]: https://github.com/adorsys/keycloak-config-cli/compare/v6.1.6...v6.1.7
[6.1.6]: https://github.com/adorsys/keycloak-config-cli/compare/v6.1.5...v6.1.6
[6.1.5]: https://github.com/adorsys/keycloak-config-cli/compare/v6.1.3...v6.1.5
[6.1.3]: https://github.com/adorsys/keycloak-config-cli/compare/v6.1.2...v6.1.3
[6.1.2]: https://github.com/adorsys/keycloak-config-cli/compare/v6.1.1...v6.1.2
[6.1.1]: https://github.com/adorsys/keycloak-config-cli/compare/v6.1.0...v6.1.1
[6.1.0]: https://github.com/adorsys/keycloak-config-cli/compare/v6.0.2...v6.1.0
[6.0.2]: https://github.com/adorsys/keycloak-config-cli/compare/v6.0.1...v6.0.2
[6.0.1]: https://github.com/adorsys/keycloak-config-cli/compare/v6.0.0...v6.0.1
[6.0.0]: https://github.com/adorsys/keycloak-config-cli/compare/v5.12.0...v6.0.0
[5.12.0]: https://github.com/adorsys/keycloak-config-cli/compare/v5.11.1...v5.12.0
[5.11.1]: https://github.com/adorsys/keycloak-config-cli/compare/v5.11.0...v5.11.1
[5.11.0]: https://github.com/adorsys/keycloak-config-cli/compare/v5.10.0...v5.11.0
[5.10.0]: https://github.com/adorsys/keycloak-config-cli/compare/v5.9.0...v5.10.0
[5.9.0]: https://github.com/adorsys/keycloak-config-cli/compare/v5.8.0...v5.9.0
[5.8.0]: https://github.com/adorsys/keycloak-config-cli/compare/v5.7.0...v5.8.0
[5.7.0]: https://github.com/adorsys/keycloak-config-cli/compare/v5.6.1...v5.7.0
[5.6.1]: https://github.com/adorsys/keycloak-config-cli/compare/v5.6.0...v5.6.1
[5.6.0]: https://github.com/adorsys/keycloak-config-cli/compare/v5.5.0...v5.6.0
[5.5.0]: https://github.com/adorsys/keycloak-config-cli/compare/v5.4.0...v5.5.0
[5.4.0]: https://github.com/adorsys/keycloak-config-cli/compare/v5.3.1...v5.4.0
[5.3.1]: https://github.com/adorsys/keycloak-config-cli/compare/v5.3.0...v5.3.1
[5.3.0]: https://github.com/adorsys/keycloak-config-cli/compare/v5.2.2...v5.3.0
[5.2.2]: https://github.com/adorsys/keycloak-config-cli/compare/v5.2.1...v5.2.2
[5.2.1]: https://github.com/adorsys/keycloak-config-cli/compare/v5.2.0...v5.2.1
[5.2.0]: https://github.com/adorsys/keycloak-config-cli/compare/v5.1.0...v5.2.0
[5.1.0]: https://github.com/adorsys/keycloak-config-cli/compare/v5.0.0...v5.1.0
[5.0.0]: https://github.com/adorsys/keycloak-config-cli/compare/v4.9.0...v5.0.0
[4.9.0]: https://github.com/adorsys/keycloak-config-cli/compare/v4.8.1...v4.9.0
[4.8.1]: https://github.com/adorsys/keycloak-config-cli/compare/v4.8.0...v4.8.1
[4.8.0]: https://github.com/adorsys/keycloak-config-cli/compare/v4.7.0...v4.8.0
[4.7.0]: https://github.com/adorsys/keycloak-config-cli/compare/v4.6.1...v4.7.0
[4.6.1]: https://github.com/adorsys/keycloak-config-cli/compare/v4.6.0...v4.6.1
[4.6.0]: https://github.com/adorsys/keycloak-config-cli/compare/v4.5.0...v4.6.0
[4.5.0]: https://github.com/adorsys/keycloak-config-cli/compare/v4.4.0...v4.5.0
[4.4.0]: https://github.com/adorsys/keycloak-config-cli/compare/v4.3.0...v4.4.0
[4.3.0]: https://github.com/adorsys/keycloak-config-cli/compare/v4.2.0...v4.3.0
[4.2.0]: https://github.com/adorsys/keycloak-config-cli/compare/v4.1.0...v4.2.0
[4.1.0]: https://github.com/adorsys/keycloak-config-cli/compare/v4.0.1...v4.1.0
[4.0.1]: https://github.com/adorsys/keycloak-config-cli/compare/v4.0.0...v4.0.1
[4.0.0]: https://github.com/adorsys/keycloak-config-cli/compare/v3.4.0...v4.0.0
[3.4.0]: https://github.com/adorsys/keycloak-config-cli/compare/v3.3.1...v3.4.0
[3.3.1]: https://github.com/adorsys/keycloak-config-cli/compare/v3.3.0...v3.3.1
[3.3.0]: https://github.com/adorsys/keycloak-config-cli/compare/v3.2.0...v3.3.0
[3.2.0]: https://github.com/adorsys/keycloak-config-cli/compare/v3.1.3...v3.2.0
[3.1.3]: https://github.com/adorsys/keycloak-config-cli/compare/v3.1.2...v3.1.3
[3.1.2]: https://github.com/adorsys/keycloak-config-cli/compare/v3.1.1...v3.1.2
[3.1.1]: https://github.com/adorsys/keycloak-config-cli/compare/v3.1.0...v3.1.1
[3.1.0]: https://github.com/adorsys/keycloak-config-cli/compare/v3.0.0...v3.1.0
[3.0.0]: https://github.com/adorsys/keycloak-config-cli/compare/v2.6.3...v3.0.0
[2.6.3]: https://github.com/adorsys/keycloak-config-cli/compare/v2.6.2...v2.6.3
[2.6.2]: https://github.com/adorsys/keycloak-config-cli/compare/v2.6.1...v2.6.2
[2.6.1]: https://github.com/adorsys/keycloak-config-cli/compare/v2.6.0...v2.6.1
[2.6.0]: https://github.com/adorsys/keycloak-config-cli/compare/v2.5.0...v2.6.0
[2.5.0]: https://github.com/adorsys/keycloak-config-cli/compare/v2.4.0...v2.5.0
[2.4.0]: https://github.com/adorsys/keycloak-config-cli/compare/v2.3.0...v2.4.0
[2.3.0]: https://github.com/adorsys/keycloak-config-cli/compare/v2.2.0...v2.3.0
[2.2.0]: https://github.com/adorsys/keycloak-config-cli/compare/v2.1.0...v2.2.0
[2.1.0]: https://github.com/adorsys/keycloak-config-cli/compare/v2.0.2...v2.1.0
[2.0.2]: https://github.com/adorsys/keycloak-config-cli/compare/v2.0.1...v2.0.2
[2.0.1]: https://github.com/adorsys/keycloak-config-cli/compare/v2.0.0...v2.0.1
[2.0.0]: https://github.com/adorsys/keycloak-config-cli/compare/v1.4.0...v2.0.0
[1.4.0]: https://github.com/adorsys/keycloak-config-cli/compare/v1.3.1...v1.4.0
[1.3.1]: https://github.com/adorsys/keycloak-config-cli/compare/v1.3.0...v1.3.1
[1.3.0]: https://github.com/adorsys/keycloak-config-cli/compare/v1.2.0...v1.3.0
[1.2.0]: https://github.com/adorsys/keycloak-config-cli/compare/v1.1.2...v1.2.0
[1.1.2]: https://github.com/adorsys/keycloak-config-cli/compare/v1.1.1...v1.1.2
[1.1.1]: https://github.com/adorsys/keycloak-config-cli/compare/v1.1.0...v1.1.1
