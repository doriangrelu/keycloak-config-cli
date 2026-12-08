# Interactive Shell

The shell is a guided editor for the realm definition files. It asks questions, explains the choices, and writes the clients, roles and groups of a realm in the files you later import with keycloak-config-cli. You do not need to know the export format of Keycloak: the shell translates your answers into the right keys, and applies [rules](../advanced/shell-rules.md) that keep the result safe.

The shell edits files. It connects to Keycloak only when you ask it to, with [`connect`](#connecting-to-keycloak); connected, it shows what importing the opened realm would change and imports it, see [Dry run and import](#dry-run-and-import), and it extracts a realm of the server into files, see [Extracting a realm](#extracting-a-realm); it also compares an element of the files with the target, see [Comparing with the target](#comparing-with-the-target). [The connected mode end to end](#the-connected-mode-end-to-end) follows the whole path on the sample Keycloak, and [Known limits](#known-limits) says what it does not do.

## Pages

- [Commands](../reference/shell-commands.md): every command, its questions and options, with examples of output.
- [Files](../advanced/shell-realm-layouts.md): how a realm is stored, `realm format`, comments, placeholders and the first declaration of a type.
- [Rules](../advanced/shell-rules.md): the rules that set defaults and check each change, and how an organisation adds or disables rules.

## Starting the shell

```bash
java -jar keycloak-config-cli.jar --run.operation=SHELL --shell.root=./realms
```

`shell.root` is the folder that holds one folder per realm, or the folder of a single realm, see [Two layouts](#two-layouts). It defaults to the working directory.

| Property | Environment Variable | Default | Description |
|----------|---------------------|---------|-------------|
| `run.operation` | `RUN_OPERATION` | `IMPORT` | Set to `SHELL` to start the shell |
| `shell.root` | `SHELL_ROOT` | `.` | Folder holding one folder per realm, or the files of a single realm |
| `shell.realm` | `SHELL_REALM` | - | Folder of a realm to open before the first command (`.` or its name for a single-realm root) |
| `shell.target` | `SHELL_TARGET` | - | Target of `kcc-targets.yaml` to connect to before the first command, see [Connecting to Keycloak](#connecting-to-keycloak) |
| `shell.command` | `SHELL_COMMAND` | - | One command to run, then exit |
| `shell.script` | `SHELL_SCRIPT` | - | File of commands to run in one session, then exit |
| `shell.rules` | `SHELL_RULES` | - | File of the rules of your organisation, see [Rules](../advanced/shell-rules.md) |

Without `shell.command` and `shell.script`, an interactive session starts. Questions are asked on the console and an invalid answer is asked again.

## Two layouts

The shell reads a folder as a realm folder when it holds at least one file (`.json`, `.yaml` or `.yml`, not hidden) that declares a top-level `realm` key. The key is looked for without rendering the file, so a placeholder counts (`realm: "{{env}}-shop"`), and so does a file that cannot be read before rendering, as long as a `realm` line is found in its text. A file without `realm` (a `kcc-targets.yaml`, a notes file) is not a realm file: it is never loaded, formatted, reorganized, dry-run or imported as part of the realm.

`shell.root` is organised in one of two ways:

```text
realms/                    realms/
├── shop/                  ├── 00-realm.yaml
│   ├── 00-realm.yaml      ├── 20-clients.yaml
│   └── 20-clients.yaml    └── kcc-targets.yaml
├── hr/
│   └── 00-realm.yaml
└── bin/            (no realm file: not a realm)
```

- **One folder per realm** (left): each subfolder with a realm file is a realm. [`realm list`](../reference/shell-commands.md#realm-list) shows those only, and [`realm open`](../reference/shell-commands.md#realm-open-folder) refuses the others.
- **The root is the realm** (right): the root holds realm files, so it is the folder of a single realm. `realm list` shows the name of the root folder alone, and `realm open` and `shell.realm` accept that name or `.`. The prompt shows the name of the folder (`kcc:realms>`), and `kcc-targets.yaml` is read in that folder, next to the realm files. [`realm create`](../reference/shell-commands.md#realm-create) and [`realm extract`](../reference/shell-commands.md#realm-extract-realm) are refused with exit code `2`: `The root of the shell is the folder of the realm 'realms': start the shell on its parent folder to create or extract another realm`.

A realm folder owns its sub-folders, at any depth: the realm files of `clients/` or `clients/web/` belong to the realm of the folder, and a file is named by its path in the folder (`clients/20-web.yaml`).

```text
shop/
├── 00-realm.yaml
├── clients/
│   ├── 20-web.yaml
│   └── 09-test.qua.yaml
└── roles/
    └── 30-roles.yaml
```

Hidden files and folders (a name that starts with `.`) are not read, and neither is a sub-folder reached through a link (the command-line import with `**` does follow it, the shell does not). `realm list` and the detection of a realm folder look at the first level only. The files of one realm folder must all declare the same realm: otherwise the shell stops with exit code `2`, `The files of the realm folder 'shop' declare different realms: 'shop' (00-realm.yaml), 'other' (other/00-realm.yaml): keep the files of one realm per folder`. A root that holds realm files and realm folders is no longer refused: the realm folders are sub-folders of the realm of the root. A root with no realm file: [`realm create`](../reference/shell-commands.md#realm-create) or [`realm extract`](../reference/shell-commands.md#realm-extract-realm) makes the first one.

### The realm opened at start

Without `shell.realm`, the shell opens the realm when the folder leaves no doubt, and says so:

- the root is the folder of a single realm: opened in every mode, interactive or script, `Opened the realm folder 'realms': the root of the shell is the folder of a single realm`;
- the root holds one realm folder only: opened in an interactive session only (no `shell.command`, no `shell.script`), `Opened the realm folder 'shop': the only realm folder of the root`. A script keeps opening nothing by itself, so its commands do not depend on what the root happens to hold.

`shell.realm` has priority. The realm folder opened at the start, by `shell.realm` or automatically, is checked: it stops the launch (exit code `2`) when its files declare different realms. The command-line import (without `--run.operation=SHELL`) is not affected: it imports the folders you give it in `import.files.locations`.

## Connecting to Keycloak

The shell can connect to a Keycloak server, for the commands that work on the server. A server is a named target of the file `kcc-targets.yaml`, in `shell.root` (when the root is the folder of a single realm, the file sits next to the realm files and is never read as one). The file holds no secret.

```yaml
targets:
  local:
    url: http://localhost:8080
    user: admin
  dev:
    url: https://keycloak.dev.example.org
    login-realm: kcc
    client-id: kcc-dev
    grant-type: client_credentials
    ssl-verify: true
    connect-timeout: 15s
```

| Field | Default | Description |
|-------|---------|-------------|
| `url` | required | Base URL of Keycloak |
| `login-realm` | `master` | Realm the user or the client logs in to |
| `client-id` | `admin-cli` | Client used to log in |
| `grant-type` | `password` | `password` (a user and a password) or `client_credentials` (a client and its secret) |
| `user` | required for `password` | User to log in with |
| `ssl-verify` | `true` | Whether the certificate of the server is verified |
| `connect-timeout` | `10s` | How long to wait for the server to accept the connection; a unit is required (`500ms`, `10s`, `1m`). A server that accepts it but does not answer is waited for 10 seconds, or `connect-timeout` when larger |

A target name holds letters, digits, `-` and `_`. The file is read on every command, so an edit is seen without restarting the shell. An unknown field, a missing `url`, a missing `user` for the `password` grant, an invalid value, or a secret written in the file (`password`, `client-secret`, `secret`) is refused with exit code `2`, and the message names the target and the field. The file is optional: without it there is no target. A target does not use `keycloak.http-proxy`: `connect` reaches the server directly.

### The password or the secret

The password (grant `password`) or the secret of the client (grant `client_credentials`) is never read from the file:

| Environment variable | Used for |
|----------------------|----------|
| `KCC_<TARGET>_PASSWORD` | The password of the `user`, for the `password` grant |
| `KCC_<TARGET>_SECRET` | The secret of the client, for the `client_credentials` grant |

`<TARGET>` is the name of the target in upper case, with `-` replaced by `_`: the target `my-dev` reads `KCC_MY_DEV_PASSWORD`. Two names that give the same variable (`my-dev` and `my_dev`) are refused. When the variable is not set, or empty, the shell asks for the secret without echo. In [script mode](#script-mode) nothing can be asked: a missing variable fails with exit code `2`.

### Connecting

In a session, [`connect <target>`](../reference/shell-commands.md#connect-target) opens the connection, [`disconnect`](../reference/shell-commands.md#disconnect) closes it, and [`target list`](../reference/shell-commands.md#target-list) shows the targets. The prompt shows the opened realm and the connected target: `kcc>`, `kcc:shop>`, `kcc@dev>`, `kcc:shop@dev>`.

For a script, `shell.target` connects before the first command. The secret comes from the environment:

```bash
KCC_DEV_SECRET=... java -jar keycloak-config-cli.jar --run.operation=SHELL --shell.root=./realms \
  --shell.target=dev --shell.command="target list"
```

A target that cannot be connected stops the launch with the exit code of the cause (`2`, `3` or `4`). In an interactive session, the secret of `shell.target` is asked on the console. The connection is closed when the shell exits.

### Dry run and import

Once connected, the shell imports the opened realm: connect, look at the changes, then import them.

```text
kcc> realm open shop
✔ Realm 'shop' opened (2 clients, 3 roles, 1 groups)
kcc:shop> connect dev
✔ Connected to dev (https://keycloak.dev.example.org, Keycloak 26.5.3)
kcc:shop@dev> realm dry-run
Dry run of 'shop' on dev (https://keycloak.dev.example.org)
? Value of 'shopSecret':
Realm 'shop': 1 change(s)
  + Client 'shop-web'
Dry run: 1 change(s) pending.
kcc:shop@dev> realm import
Import of 'shop' on dev (https://keycloak.dev.example.org)
Realm 'shop': 1 change(s)
  + Client 'shop-web'
? Apply these 1 change(s) to dev? [y/N]: y
✔ Realm 'shop' imported on dev: 1 change(s) applied
kcc:shop@dev> realm dry-run
Dry run of 'shop' on dev (https://keycloak.dev.example.org)
Realm 'shop': 0 change(s)
Dry run: no change pending.
```

The values of the variables come from `--var <name>=<value>`, the session, `KCC_VAR_<name>`, the default value of the placeholder, or a question; the session remembers them until the realm or the target changes. The files imported, the options and the deletions are the ones of the command-line import. See [`realm dry-run`](../reference/shell-commands.md#realm-dry-run) and [`realm import`](../reference/shell-commands.md#realm-import).

In a script, give the values with `--var` or `KCC_VAR_<name>`, and `--apply` to import:

```bash
KCC_DEV_SECRET=... KCC_VAR_shopSecret=... java -jar keycloak-config-cli.jar --run.operation=SHELL \
  --shell.root=./realms --shell.realm=shop --shell.target=dev --shell.command="realm import --apply"
```

In script mode (`shell.command` or `shell.script`), `realm dry-run` ends with exit code `10` when changes are pending, as the command-line [dry run](../advanced/ci-and-dry-run.md) does; in an interactive session, pending changes are not an error.

### Extracting a realm

A realm made by hand in the admin console is brought under the files with [`realm extract`](../reference/shell-commands.md#realm-extract-realm): connect, extract, then check with a dry run that the files match the target.

```text
kcc> connect dev
✔ Connected to dev (https://keycloak.dev.example.org, Keycloak 26.5.3)
kcc@dev> realm extract shop
✔ Realm 'shop' extracted to shop/: 00-realm.yaml, 20-clients.yaml, 30-roles.yaml, 40-groups.yaml
Variables to give at import: googleClientSecret, smtpPassword
(client secrets read from dev and kept for this session)
✔ Realm 'shop' opened (2 clients, 2 roles, 2 groups)
kcc:shop@dev> realm dry-run --var googleClientSecret=... --var smtpPassword=...
Dry run of 'shop' on dev (https://keycloak.dev.example.org)
Realm 'shop': 0 change(s)
  (not compared: smtpServer.password of Realm settings 'shop', Keycloak hides it)
  (not compared: config.clientSecret of Identity provider 'google', Keycloak hides it)
Dry run: no change pending.
```

The files hold no secret: each one is a placeholder (`{{shopSecret}}`, `{{googleClientSecret}}`, `{{smtpPassword}}`). The current secrets of the confidential clients are read and kept in the memory of the session, never written nor shown; the secrets Keycloak never gives back are listed, to give at import. A few realms show one change on the first dry run, such as a realm with a user profile of its own: see [Known limits](#known-limits). Commit the folder, then change it with the shell.

### Comparing with the target

A setting changed by hand in the admin console is found, and written in the files, with the `diff` commands: [`client diff`, `role diff`, `group diff` and `realm diff`](../reference/shell-commands.md#comparing-with-the-target). Say the files of `shop` write its redirect URI and its web origin, and someone enabled the front-channel logout of `shop` in the console, and added a redirect URI to try something:

```text
kcc:shop@dev> client diff shop
Client 'shop' on dev, compared with the files of 'shop':
In Keycloak, not in the files:
  frontchannelLogout: true
Different:
  redirectUris: files [https://shop.example.org/*] | Keycloak [http://localhost:3000/*, https://shop.example.org/*]
Not compared:
  secret (a secret)
```

The key is written as in the files. Keep the setting by writing it in `20-clients.yaml`, with the key shown:

```yaml
  - clientId: shop
    frontchannelLogout: true
    redirectUris:
      - https://shop.example.org/*
    webOrigins:
      - https://shop.example.org
```

Then compare again:

```text
kcc:shop@dev> client diff shop
Client 'shop' on dev, compared with the files of 'shop':
Different:
  redirectUris: files [https://shop.example.org/*] | Keycloak [http://localhost:3000/*, https://shop.example.org/*]
Not compared:
  secret (a secret)
```

The redirect URI was only a test: the next `realm import` removes it, as it undoes any change made by hand on a key the files declare. The `diff` commands write nothing and end with code `0`; secrets are never compared nor shown, and the variables take their value from `--var`, the session, `KCC_VAR_<name>` or their default, without any question.

### The connected mode end to end

The whole path on the Keycloak of the [sample](../../sample/README.md#the-target-of-the-sample): a realm `handmade` made by hand in the admin console (a confidential client `shop` with its secret, a public client `web`, a realm role, a client role, a group `staff` with both roles, and the login with an email turned off) is brought under the files, a setting changed later in the console is found with `client diff`, and the import brings Keycloak back to the files. The outputs below were captured on the sample: the realm of scenario 14, changed in the console as scenario 15 changes its own; the target `sample` declares `url: http://keycloak:8080` and `user: admin`, and its password comes from `KCC_SAMPLE_PASSWORD`, so `connect` asks nothing.

Connect, extract the realm, and check right away that the files match the target:

```text
kcc> connect sample
✔ Connected to sample (http://keycloak:8080, Keycloak 26.5.3)
kcc@sample> realm extract handmade
✔ Realm 'handmade' extracted to handmade/: 00-realm.yaml, 20-clients.yaml, 30-roles.yaml, 40-groups.yaml
(client secrets read from sample and kept for this session)
✔ Realm 'handmade' opened (2 clients, 2 roles, 1 groups)
Rule findings:
  20-clients.yaml:13 web
    [required] client.spa.pkce: A front-end application must use PKCE with S256: the browser cannot keep a secret.
kcc:handmade@sample> realm dry-run
Dry run of 'handmade' on sample (http://keycloak:8080)
Realm 'handmade': 0 change(s)
Dry run: no change pending.
```

- The realm has no identity provider, SMTP server nor LDAP storage, so there is no `Variables to give at import` line: the only secret, the one of `shop`, is written `secret: "{{shopSecret}}"` and its current value is kept in the memory of the session. The dry run asks nothing.
- Opening the realm reports the rules it does not meet: the public client `web`, made in the console, does not use PKCE. The extraction writes the realm as it is; fix it with [`client edit`](../reference/shell-commands.md#client-edit-clientid) when you are ready.
- `20-clients.yaml` holds what was configured, without the defaults of Keycloak:

```yaml
realm: handmade
clients:
  - clientId: shop
    secret: "{{shopSecret}}"
    redirectUris:
      - https://shop.example.org/*
    webOrigins:
      - https://shop.example.org
    publicClient: false
    protocol: openid-connect
    attributes:
      client.secret.creation.time: "1796133598"
  - clientId: web
    redirectUris:
      - https://web.example.org/*
    webOrigins:
      - https://web.example.org
    publicClient: true
    protocol: openid-connect
```

Commit the folder. Later, someone turns on the front-channel logout of `shop` in the admin console and adds a redirect URI to try something. `client diff` shows both changes, and the dry run shows what the import would undo:

```text
kcc:handmade@sample> client diff shop
Client 'shop' on sample, compared with the files of 'handmade':
In Keycloak, not in the files:
  frontchannelLogout: true
Different:
  redirectUris: files [https://shop.example.org/*] | Keycloak [http://localhost:3000/*, https://shop.example.org/*]
Not compared:
  secret (a secret)
kcc:handmade@sample> realm dry-run
Dry run of 'handmade' on sample (http://keycloak:8080)
Realm 'handmade': 1 change(s)
  ~ Client 'shop' (redirectUris)
Dry run: 1 change(s) pending.
```

The files declare the redirect URIs of `shop`, so the import brings them back. They do not declare `frontchannelLogout`, so the import keeps the value set in the console, and the dry run does not list it. Import, then compare again:

```text
kcc:handmade@sample> realm import --apply
Import of 'handmade' on sample (http://keycloak:8080)
Realm 'handmade': 1 change(s)
  ~ Client 'shop' (redirectUris)
✔ Realm 'handmade' imported on sample: 1 change(s) applied
kcc:handmade@sample> client diff shop
Client 'shop' on sample, compared with the files of 'handmade':
In Keycloak, not in the files:
  frontchannelLogout: true
Not compared:
  secret (a secret)
kcc:handmade@sample> realm dry-run
Dry run of 'handmade' on sample (http://keycloak:8080)
Realm 'handmade': 0 change(s)
Dry run: no change pending.
```

Without `--apply`, `realm import` asks `Apply these 1 change(s) to sample? [y/N]` first. The front-channel logout is still listed: decide whether to keep it. To keep it, write `frontchannelLogout: true` in the client `shop` of `20-clients.yaml`; `client diff shop` then lists only the secret, under `Not compared`. To undo it, write `frontchannelLogout: false` and import. Commit the change.

The secret of `shop` stays in the memory of the session until the realm or the target changes. In a new session, give it with `--var shopSecret=...` or `KCC_VAR_shopSecret`, or answer the question of `realm dry-run` and `realm import`; `client diff` does not need it.

### Known limits

What the connected mode does not do, or not exactly:

- **Secrets Keycloak hides are not compared.** Keycloak answers `**********` for the SMTP password, the secrets of an identity provider or the bind credential of an LDAP storage. The import cannot compare them: a change of such a secret alone is neither announced by `realm dry-run` nor applied by `realm import`; it is sent when its element is updated for another reason. The dry run notes each one, `(not compared: smtpServer.password of Realm settings 'shop', Keycloak hides it)`. See [Secrets Keycloak hides](../advanced/ci-and-dry-run.md#secrets-keycloak-hides).
- **A realm with a user profile of its own** shows one change on the first dry run after `realm extract`, `~ Realm settings '<realm>' (attributes)`: the import adds the attribute `userProfileEnabled`, once. The next dry runs show no change.
- **An identity provider without a first broker login flow** (created through the admin API; the admin console sets one) shows `~ Identity provider '<alias>' (firstBrokerLoginFlowAlias)` once: the import sets the flow of Keycloak, `first broker login`.
- **A client with Authorization Services** was once listed as an update right after its extraction, `~ Client authorization '<clientId>'`, without a cause found; usually it is not. See the limits of the [dry run](../advanced/ci-and-dry-run.md#limits).
- **The secrets found by `realm extract` follow a rule, not a certainty.** A secret becomes a variable by its place (the secret of a client, the SMTP server, the configuration of an identity provider or of an authenticator, an LDAP bind credential, the private keys of a SAML client) and, inside those configurations, by its name (`secret`, `password`, `privateKey`, `apiKey`) or because Keycloak hides it. A secret Keycloak gives in clear under another name, elsewhere, is written as it is: read the extracted files before committing them. See [`realm extract`](../reference/shell-commands.md#realm-extract-realm).
- **Service accounts are not extracted**, even with `--with-users`, and neither are the users of a directory; the roles given to the service account of a client are not in the files.
- **`diff` compares the objects of a list on what the files write in them.** A field Keycloak fills on its own (`consentRequired` of a protocol mapper, `trustEmail` of an identity provider...) is not compared when the files do not write it, so a change made in the console to such a field is not reported. See [The sections](../reference/shell-commands.md#the-sections).
- **A key the files do not declare stays as set in the console** after an import: the import keeps what the files do not write. `client diff` lists it under `In Keycloak, not in the files` until it is written in the files, as `frontchannelLogout` above.
- **The roles and clients of Keycloak read from the reference realm** when the target cannot be read: the warning `Keycloak built-in roles and clients read from the reference realm: <reason>` is shown only by a command that prints its output (`realm open`, `realm extract`, `role create`, `group create`, `group edit`); another command uses the reference realm without saying it, and the next of those commands says it. See [Where the roles and clients of Keycloak come from](../reference/shell-commands.md#where-the-roles-and-clients-of-keycloak-come-from).

## A session

A session works on one realm at a time. `realm open <folder>`, `realm create` or `realm extract <realm>` (connected) opens a realm; the other commands (`client`, `role`, `group`, `variables`, `realm show`, `realm format`, `realm reorganize`) work on it. `realm list` and `rules list` need no open realm.

| Command | Purpose |
|---------|---------|
| `realm format` | Rewrite the files in the layout of the shell, without changing their content |
| `realm reorganize` | Move the elements of a realm to the standard files (`00-realm`, `20-clients`, `30-roles`, `40-groups`, `50-links`) |

A raw export of Keycloak must go through `realm format` first; see [`realm reorganize`](../reference/shell-commands.md#realm-reorganize).

```text
> realm list
shop
> realm open shop
✔ Realm 'shop' opened (2 clients, 3 roles, 1 groups)
> client list
shop-api  api  20-clients.yaml:2
shop-web  spa  20-clients.yaml:9
```

Answering a question:

- type the answer and press Enter;
- a proposal is written `(default: shop)` after the question: press Enter to take it;
- an optional answer has a grey help line under the question, and is typed on the next line after `❯`: Enter keeps the default, or gives nothing when there is none, and `-` gives nothing;
- in a numbered list, answer with the number (several numbers separated by commas when the question allows it); in a terminal, the list is chosen with the arrow keys instead, see [Keyboard](#keyboard).

Every text answer accepts a value, a Mustache placeholder (`{{appUrl}}`) or a mix (`{{env}}-shop`). See [Files](../advanced/shell-realm-layouts.md).

## Keyboard

In a terminal (Windows Terminal, Git Bash, a Linux or macOS terminal), the shell reads the keyboard itself and a choice is made with the arrow keys instead of a number:

| Key | Effect |
|-----|--------|
| Up, Down | Move in the list |
| Space | Check or uncheck an option, in a question that accepts several |
| Letters | Filter a list of more than 8 options; Backspace removes a letter |
| Enter | Confirm the choice |
| Escape, twice | In a list, abandon the command (`Command cancelled.`) |
| Ctrl+C | In a question or a list, abandon the command (`Command cancelled.`), the shell goes on; at the prompt, clear the line |
| Ctrl+D | At the prompt, quit the shell; in a list or in a question not yet answered, abandon the command |

At start, abandoning the secret of `shell.target` with Ctrl+C or Ctrl+D ends the launch with exit code `2`, as when no secret can be read.

The commands typed at the prompt are kept in a history for the session, in memory only: Up and Down at the prompt bring them back, and nothing typed in answer to a question is ever kept. Accented and other non-ASCII characters can be typed and are written in the encoding of the terminal.

Git Bash runs the shell directly, without `winpty`: `java -jar keycloak-config-cli.jar --run.operation=SHELL --shell.root=<folder>`.

Without a terminal (input piped from another command or read from a file, as in [script mode](#script-mode)), nothing changes: a choice is a numbered list, answered with the number.

## Colours

In an interactive session on a terminal, the shell colours its output and leaves a blank line before each question and around the result of each command. Colours help to read; they never carry the meaning alone, since the symbols and the words are always written.

| Element | Colour |
|---------|--------|
| Success `✔`, creation `+` of a dry run or an import, "In the files, not in Keycloak" of a diff | Green |
| Warning `⚠`, update `~`, `[advice]`, "Different" of a diff | Yellow |
| Error `✖`, deletion `-`, `[required]`, "In Keycloak, not in the files" | Red |
| The opened realm in the prompt | Cyan |
| The connected target in the prompt | Magenta |
| The selected item of a list, the names of clients, roles and groups, the commands and options of `help` | Bold cyan |
| Titles (the question, `Realm 'x': n change(s)`, sections, the groups and sections of `help`) | Bold |
| Help, explanations, defaults, file and line, `Not compared`, the types and `[Optional]` of `help` | Grey |
| `[Mandatory]` in the help of a command | Yellow |

`help` lists the commands group by group, each group after a blank line; `help <command>` shows the help of one command. Their text is the one of Spring Shell; `<command> --help` writes the same help without colours.

The symbols are `✔`, `⚠`, `✖` and `❯` in an interactive session (JLine writes Unicode, also to a Windows console). The output of the launcher (scripts, `shell.command`, start-up messages) that is not UTF-8 (a console in a legacy code page) gets `OK`, `!`, `X` and `>` instead, so a message is never written with `?` or damaged characters.

Colours are off, with the same text, symbols and exit codes:

- when `NO_COLOR` is defined and not empty (`NO_COLOR=1 java -jar keycloak-config-cli.jar --run.operation=SHELL ...`), see [configuration](../reference/configuration.md#run-properties);
- in [script mode](#script-mode) (`shell.command`, `shell.script`), where the output is also compact, without blank lines, and holds no escape sequence, so a log or a CI report stays readable;
- when the output is redirected to a file or a pipe, or the terminal is `dumb`.

The command-line import and normalization never write colours either.

An error shows `✖ <message>` in red in an interactive session, and still `Unable to run command <command> : <message>` in any session that is not a JLine terminal (a `dumb` terminal, piped input); in script mode the message is written as it is. Abandoning a command with Ctrl+C writes `Command cancelled.` in grey.

```text
kcc:shop> client create

? Client id (default: shop-web):
...
✔ Client 'shop-web' written to shop/20-clients.yaml
  Set by the rules: fullScopeAllowed = false

kcc:shop> client edit unknown

✖ Client 'unknown' does not exist: 'client list' shows the clients of the realm
```

## Script mode

For a script or a CI pipeline the shell never waits for an answer. Give the answers as options of the command: a question that is not answered takes its proposal, and fails with exit code `2` when it has none.

Open a realm and run one command:

```bash
java -jar keycloak-config-cli.jar --run.operation=SHELL --shell.root=./realms \
  --shell.realm=shop \
  --shell.command="client create --id=shop-web --type=spa --url=https://shop.example.com --declare-type"
```

Run a file of commands in one session, one command per line:

```bash
java -jar keycloak-config-cli.jar --run.operation=SHELL --shell.root=./realms \
  --shell.script=create-shop.kcc
```

The path of `shell.script` is relative to the working directory, not to `shell.root`.

```text
# create-shop.kcc
realm create --folder=shop --realm=shop --format=yaml
role create --name=customer --declare-type
client create --id=shop-web --type=spa --url=https://shop.example.com --declare-type
group create --name=customers --realm-roles=customer --declare-type
```

Empty lines and lines starting with `#` are ignored. Each command is printed after `> ` before its result. The first command that fails stops the script with its exit code and the line, for example `Stopped at line 3: client create ...`; a `realm dry-run` that finds changes (code `10`) is not a failure and does not stop it. The values of `--var` options are printed as `***`. The commands run in one session, so `realm create` opens the realm for the next ones, and `shell.realm` can open an existing one first. A line that has run stays written when a later line fails: nothing is rolled back.

`shell.command` and `shell.script` cannot be used together. A `shell.script` file that does not exist fails with exit code `2` before any command runs; a file with no command prints `No command in <file>` and succeeds.

Use `--declare-type` the first time a script writes an element of a type: see [Files](../advanced/shell-realm-layouts.md#the-first-declaration-of-a-type).

## Exit codes

| Code | Meaning |
|------|---------|
| `0` | Success, including a command that only gave advice |
| `2` | Invalid use or configuration: unknown command, option, realm, client, role, group or target; a missing answer, secret or variable value in script mode; no opened realm for an import or a `diff`, or no connection for an import, an extraction or a `diff`; an invalid or existing folder for `realm extract`; an element a `diff` finds only in the files or only on the target; an invalid import file; a change refused by the [rules](../advanced/shell-rules.md); a read-only realm; an invalid rules file or `kcc-targets.yaml`; `shell.command` with `shell.script` |
| `3` | Keycloak cannot be reached or did not answer in time (`connect`, `shell.target`, `realm dry-run`, `realm import`, `realm extract`, the `diff` commands) |
| `4` | Keycloak refused the login of the target (`connect`, `shell.target`, and any command that calls the target) or an operation of an import (`realm dry-run`, `realm import`); the target has no such realm (`realm extract`, the `diff` commands) |
| `10` | `realm dry-run` found pending changes; in a `shell.script`, the script goes on and ends with `10` when no command failed |

Other codes of [Exit Codes](../reference/exit-codes.md) apply to the cause of an unexpected failure. An invalid rules file stops the shell before the first command, whatever the command.
