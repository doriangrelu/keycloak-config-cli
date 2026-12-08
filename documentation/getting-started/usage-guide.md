# Using keycloak-config-cli

This guide answers "how do I ..." questions, one journey at a time: each one gives the commands to copy, what you should see, and a link to the reference page that holds the details. Read the [Quick Start](first-import.md) first if you have never run the tool.

- [1. Run it](#1-run-it)
- [2. Apply a realm from files](#2-apply-a-realm-from-files)
- [3. Variables and secrets](#3-variables-and-secrets)
- [4. In a CI pipeline](#4-in-a-ci-pipeline)
- [5. Turn an existing realm into code](#5-turn-an-existing-realm-into-code)
- [6. Edit realm files with the shell](#6-edit-realm-files-with-the-shell)
- [7. Work with a development Keycloak from the shell](#7-work-with-a-development-keycloak-from-the-shell)
- [8. The day-to-day workflow](#8-the-day-to-day-workflow)
- [9. Troubleshooting](#9-troubleshooting)

## 1. Run it

keycloak-config-cli is an executable JAR that needs Java 25. Download it from the [releases](https://github.com/doriangrelu/keycloak-config-cli/releases), or build it (`./mvnw clean package -DskipTests` gives `target/keycloak-config-cli.jar`). See [Installation](installation.md).

```bash
java -jar keycloak-config-cli.jar \
  --keycloak.url=http://localhost:8080 \
  --keycloak.user=admin \
  --keycloak.password=admin \
  --import.files.locations='./realms/shop/*'
```

There is no `--help` option. What the tool does is chosen with `run.operation`: `IMPORT` (the default), `NORMALIZE` or `SHELL`.

**Giving the properties.** Every option is a Spring Boot property, given in one of three ways:

| Way | Example |
|---|---|
| Command line argument | `--keycloak.url=http://localhost:8080` |
| Environment variable: upper case, dots become `_`, hyphens removed | `KEYCLOAK_URL=http://localhost:8080`, `IMPORT_DRYRUN=true` |
| Configuration file | `--spring.config.location=./application.yaml` |

A command line argument wins over an environment variable. Keep passwords out of the command line: use an environment variable, or files with `SPRING_CONFIG_IMPORT=configtree:/run/secrets/` (the file `/run/secrets/keycloak.password` sets `keycloak.password`).

**With Docker.** No image is published: build one from the JAR with the three-line `Dockerfile` of the [README](../../README.md#docker) (the [sample](../../sample/Dockerfile) uses the same one), then mount the files:

```bash
docker build -t keycloak-config-cli .
docker run --rm \
  -e KEYCLOAK_URL=http://keycloak.example.org:8080 \
  -e KEYCLOAK_USER=admin \
  -e KEYCLOAK_PASSWORD \
  -e IMPORT_FILES_LOCATIONS='/config/*' \
  -v "$(pwd)/realms/shop:/config:ro" \
  keycloak-config-cli
```

`-e KEYCLOAK_PASSWORD` without a value passes the variable of your own shell. Add `-it` to run the interactive [shell](#6-edit-realm-files-with-the-shell) in a container.

Reference: [Configuration Properties](../reference/configuration.md).

## 2. Apply a realm from files

**Lay out the files.** Keep one folder per realm, split by resource type. Every file starts with the same `realm` key, and the files of a realm are merged at import:

```text
realms/
└── shop/
    ├── 00-realm.yaml     realm: shop, and the settings of the realm
    ├── 20-clients.yaml   realm: shop, clients: [...]
    ├── 30-roles.yaml     realm: shop, roles: {...}
    └── 40-groups.yaml    realm: shop, groups: [...]
```

The files of a location are read in the order of their name: the numbers put a file that defines roles before a file whose groups give them. This is the layout the [shell](../advanced/shell-realm-layouts.md) writes.

**Point the tool at them** with `import.files.locations`: a file, an Ant pattern or a URL, several separated by commas. Quote the pattern so that your shell does not expand it.

```bash
--import.files.locations='./realms/shop/*'
--import.files.locations='./realms/shop/*,./realms/billing/*'
```

**Dry run first.** It computes everything a real import would do, deletions included, and writes nothing:

```bash
java -jar keycloak-config-cli.jar \
  --keycloak.url=http://localhost:8080 --keycloak.user=admin --keycloak.password=admin \
  --import.files.locations='./realms/shop/*' \
  --import.dry-run=true
```

```text
Realm 'shop': 3 change(s)
  ~ Client 'shop-web' (redirectUris)
  + Realm role 'customer'
  - Group '/old-team'
Dry run: 3 change(s) pending.
```

`+` creates, `~` updates (with the changed fields, never their values), `-` deletes. The exit code is `0` when Keycloak already matches the files, `10` when changes are pending. Add `--import.dry-run-format=json` for a JSON report, and `--import.dry-run-report-file=dry-run.json` to also write it to a file.

**Import.** Run the same command without `--import.dry-run=true`. It ends with exit code `0`; a second run changes nothing, and a new dry run says `Dry run: no change pending.`

**The files are the only truth.** For each resource type that the files of a realm declare (its key is present, even as an empty list), what no file declares is deleted. A type whose key is absent is not touched. Three things are never deleted:

- users, even when the `users` key is declared;
- the resources Keycloak creates itself (`account`, `admin-cli`, `default-roles-<realm>`, the built-in flows ...);
- the resources matched by a `protectedResources` rule of the files, for things managed elsewhere:

```yaml
realm: shop
protectedResources:
  - matcher: legacy-app
  - rule: PATTERN
    matcher: "team-.*"
```

A change made by hand in the admin console on something the files declare is undone at the next import. Read the deletions of every dry run.

Reference: [Dry Run](../advanced/ci-and-dry-run.md), [Managed Resources](how-it-works.md), [Protected Resources](../advanced/protected-resources.md), [Import File Patterns](../reference/import-patterns.md).

## 3. Variables and secrets

The same files serve every environment: what differs (host names, redirect URIs, secrets) is a Mustache placeholder.

```yaml
realm: shop
clients:
  - clientId: shop-web
    redirectUris:
      - "{{shopUrl}}/*"
  - clientId: shop-api
    secret: "{{shopApiSecret}}"
    attributes:
      access.token.lifespan: "{{tokenLifespan:300}}"
```

- `{{name}}` takes the value of the variable; `{{name:default}}` falls back to `default`.
- Put a placeholder inside double quotes, so that any value stays valid YAML or JSON.
- Templating is off by default: turn it on with `import.mustache.enabled=true`. Without it, `{{shopApiSecret}}` is sent to Keycloak as it is.
- A variable with neither a value nor a default fails the run with exit code `2`, before anything is changed. A placeholder in a YAML comment counts too.

Give the values as `import.mustache.variables.<name>`, or, for a secret, as an environment variable `KCC_VAR_<name>`:

```bash
export KCC_VAR_shopApiSecret="$SHOP_API_SECRET"   # the name as written in the placeholder, case included

java -jar keycloak-config-cli.jar \
  --import.files.locations='./realms/shop/*' \
  --import.mustache.enabled=true \
  --import.mustache.variables.shopUrl=https://shop.example.org
```

**Secrets come from the environment, never from the files.** `KCC_VAR_shopApiSecret` gives `{{shopApiSecret}}` its value, so the secret appears neither in the files nor in the command line. The name after `KCC_VAR_` is the name of the placeholder, with the same capitals (on Linux and macOS `KCC_VAR_shopapisecret` does not set `{{shopApiSecret}}`; on Windows environment variable names ignore case), and no other environment variable is read. A value given as `import.mustache.variables.<name>` wins over `KCC_VAR_<name>`, which wins over the default value of the placeholder.

Alternative: `--import.mustache.variables.shopApiSecret='${SHOP_API_SECRET}'`, in single quotes, is resolved by Spring from the environment variable `SHOP_API_SECRET`, which lets you choose its name. Avoid `IMPORT_MUSTACHE_VARIABLES_<NAME>` for a name with capitals: an environment variable binds the name in lower case, so `IMPORT_MUSTACHE_VARIABLES_SHOPAPISECRET` sets `{{shopapisecret}}`, not `{{shopApiSecret}}`.

**Resources of one environment only.** A file named with an environment, such as `20-clients.qua.yaml`, is imported only in that environment once `import.environment.variable` names the variable that holds it (`--import.environment.variable=env --import.mustache.variables.env=qua`); `20-clients.yaml` is imported everywhere. Each file left out is shown: `Skipped for environment 'prod': 20-clients.qua.yaml (environment 'qua')`. See [Environment-Specific Files](../advanced/environment-files.md).

In a CI pipeline, store the secrets in the secret store of the tool, per environment, and expose them as environment variables of the job. The dry run report and the logs never show a value.

Reference: [Templating with Mustache](../advanced/templating.md), [Mustache properties](../reference/configuration.md#mustache-templating).

## 4. In a CI pipeline

A pipeline that keeps Keycloak equal to the files of a Git repository does two things:

- on a merge request: a **dry run** against each environment, so that the reviewers see what the change does, deletions included;
- on the main branch: the **import**, environment after environment.

A minimal GitHub Actions workflow; the same steps fit any CI tool:

```yaml
name: keycloak
on:
  pull_request:
  push:
    branches: [main]

jobs:
  keycloak:
    runs-on: ubuntu-latest
    environment: qualification        # its variables and secrets: KEYCLOAK_URL, KEYCLOAK_CLIENT_SECRET, SHOP_API_SECRET
    env:
      KEYCLOAK_URL: ${{ vars.KEYCLOAK_URL }}
      KEYCLOAK_GRANTTYPE: client_credentials
      KEYCLOAK_CLIENTID: keycloak-config-cli
      KEYCLOAK_CLIENTSECRET: ${{ secrets.KEYCLOAK_CLIENT_SECRET }}
      KCC_VAR_shopApiSecret: ${{ secrets.SHOP_API_SECRET }}
      IMPORT_FILES_LOCATIONS: ./realms/shop/*
      IMPORT_MUSTACHE_ENABLED: "true"
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: "25"
      # Put keycloak-config-cli.jar in the workspace here: download a release, or build it
      - name: Dry run
        if: github.event_name == 'pull_request'
        run: |
          set +e
          java -jar keycloak-config-cli.jar \
            --import.dry-run=true --import.dry-run-report-file=dry-run.txt
          status=$?
          cat dry-run.txt >> "$GITHUB_STEP_SUMMARY"
          [ $status -eq 0 ] || [ $status -eq 10 ] || exit $status
      - name: Import
        if: github.event_name == 'push'
        run: |
          java -jar keycloak-config-cli.jar
```

For production, repeat the job with `environment: production`, after the qualification job (`needs:`), and protect that environment with a manual approval if your tool offers one. The `client_credentials` grant logs in with a client of the login realm (`keycloak.login-realm`, `master` by default) whose service account has the admin rights the import needs; `keycloak.user` and `keycloak.password` work too, with the default `password` grant. When Keycloak may still be starting, add `KEYCLOAK_AVAILABILITYCHECK_ENABLED=true`: the tool waits for it, up to `keycloak.availability-check.timeout` (`120s`).

**What to do with each exit code:**

| Code | Meaning | In the pipeline |
|---|---|---|
| `0` | Success; for a dry run, nothing to change | Go on |
| `1` | Unexpected error | Fail; read the stack trace in the log |
| `2` | Invalid configuration: an import file, a property, a missing variable, a reference to a missing resource | Fail; fix the files or the job |
| `3` | Keycloak unreachable or too slow to answer | Retry later |
| `4` | Keycloak refused: wrong credentials, missing rights, rejected or conflicting configuration | Fail; check the account and the configuration |
| `10` | Dry run only: changes are pending | On a merge request, expected: show the report. In a scheduled check of the main branch, it means someone changed Keycloak by hand: fail and investigate |

Reference: [Exit Codes](../reference/exit-codes.md), [Dry Run in a pipeline](../advanced/ci-and-dry-run.md#in-a-pipeline).

## 5. Turn an existing realm into code

Two ways, depending on what you have.

**From an export file: normalization.** It works offline on a realm export (`kc.sh export --realm shop --file shop.json`, or the partial export of the admin console), and keeps only what differs from a realm as Keycloak creates it:

```bash
java -jar keycloak-config-cli.jar \
  --run.operation=NORMALIZE \
  --normalization.files.input-locations=./exports/shop.json \
  --normalization.files.output-directory=./normalized
```

It writes one file per realm, `normalized/shop.yaml` (`--normalization.output-format=JSON` for JSON). Then replace the values that depend on the environment, and every secret, with [placeholders](#3-variables-and-secrets).

**From a development Keycloak: `realm extract`.** The shell reads the realm through the admin API and writes a folder in the standard layout, with every secret already replaced by a placeholder. See [journey 7](#7-work-with-a-development-keycloak-from-the-shell).

**Then organize and check.** To bring a normalized file to the layout of [journey 2](#2-apply-a-realm-from-files), put it in a realm folder and let the shell split it:

```bash
mkdir -p realms/shop && mv normalized/shop.yaml realms/shop/
git add realms/shop && git commit -m "Import the shop realm as it is"
java -jar keycloak-config-cli.jar --run.operation=SHELL --shell.root=./realms --shell.realm=shop \
  --shell.command="realm format"
java -jar keycloak-config-cli.jar --run.operation=SHELL --shell.root=./realms --shell.realm=shop \
  --shell.command="realm reorganize --apply"
```

`realm format` rewrites the files in the layout of the shell without changing their content; `realm reorganize` moves the elements to `00-realm`, `20-clients`, `30-roles`, `40-groups` and `50-links`. It keeps no backup: commit first. Finally, run a dry run against the realm the files come from: it should plan no change, or only changes you understand.

Reference: [Normalization](../advanced/normalization.md), [`realm extract`](../reference/shell-commands.md#realm-extract-realm), [`realm reorganize`](../reference/shell-commands.md#realm-reorganize).

## 6. Edit realm files with the shell

The shell is a guided editor of the realm files: it asks questions, explains the choices, and writes clients, roles and groups with [rules](../advanced/shell-rules.md) that keep the result safe (PKCE for a front-end application, no `*` redirect URI ...). It works offline; you can still edit the files by hand.

```bash
java -jar keycloak-config-cli.jar --run.operation=SHELL --shell.root=./realms
```

`shell.root` is the folder holding one folder per realm (the working directory by default). A session:

```text
> realm create
? Folder of the realm: shop
? Name of the realm (default: shop): {{env}}-shop
...
✔ Realm 'shop' created: shop/00-realm.yaml
> client create
> role create
> group create
> client list
> variables list
env  no default  00-realm.yaml
```

| To ... | Command |
|---|---|
| list, open, create a realm | `realm list`, `realm open <folder>`, `realm create` |
| see what the realm holds | `realm show` |
| add, change, list clients | `client create`, `client edit <clientId>`, `client list` |
| the same for roles and groups | `role create/edit <name>/list`, `group create/edit <path>/list` |
| list the placeholders to give at import | `variables list` |
| see the rules in force | `rules list` |
| rewrite the files once in the layout of the shell | `realm format` |
| move the elements to the standard files | `realm reorganize` |

`realm open` reports the elements that break a rule, by file and line. To add rules of your own, or switch a built-in one off with a reason, write a rules file and give it with `--shell.rules=./shell-rules.yaml`; see [The rules of your organisation](../advanced/shell-rules.md#the-rules-of-your-organisation).

**Script mode.** For a script or a pipeline, give the answers as options; the shell never waits. One command, on a realm opened first:

```bash
java -jar keycloak-config-cli.jar --run.operation=SHELL --shell.root=./realms --shell.realm=shop \
  --shell.command="client create --id=shop-web --type=spa --url=https://shop.example.org --declare-type"
```

Or a file of commands, run in one session (`--shell.script`, a path relative to the working directory):

```text
# create-shop.kcc
realm create --folder=shop --realm=shop --format=yaml
role create --name=customer --declare-type
client create --id=shop-web --type=spa --url={{shopUrl}} --declare-type
group create --name=customers --realm-roles=customer --declare-type
```

```bash
java -jar keycloak-config-cli.jar --run.operation=SHELL --shell.root=./realms --shell.script=create-shop.kcc
```

`--declare-type` confirms writing the first element of a type: from then on the import manages, and cleans, that type in Keycloak, so a script that omits it fails with exit code `2` (see [The first declaration of a type](shell-basics.md#the-first-declaration-of-a-type)). The first command that fails stops the script with its exit code; `shell.command` and `shell.script` cannot be used together. Import the result as in [journey 2](#2-apply-a-realm-from-files), with `--import.mustache.enabled=true` when it holds placeholders.

Reference: [Interactive Shell](shell-basics.md), [Commands](../reference/shell-commands.md), [Files](../advanced/shell-realm-layouts.md), [Rules](../advanced/shell-rules.md).

## 7. Work with a development Keycloak from the shell

Connected to a local or development Keycloak, the shell shows what importing the opened realm would change, imports it, extracts a realm made by hand, and compares an element of the files with the server. It is meant for development and qualification servers only, never for production.

**Declare the targets** in `kcc-targets.yaml`, in `shell.root`. The file holds no secret, so it can be committed:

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
```

**Give the secret** in the environment: `KCC_<TARGET>_PASSWORD` for the `password` grant, `KCC_<TARGET>_SECRET` for `client_credentials`, with the target name in upper case and `-` replaced by `_` (`my-dev` reads `KCC_MY_DEV_PASSWORD`). Unset, an interactive session asks for it without echo; a script fails with exit code `2`.

**Dry run, then import** the opened realm:

```text
kcc> realm open shop
kcc:shop> connect dev
✔ Connected to dev (https://keycloak.dev.example.org, Keycloak 26.5.3)
kcc:shop@dev> realm dry-run
Dry run of 'shop' on dev (https://keycloak.dev.example.org)
? Value of 'shopSecret':
Realm 'shop': 1 change(s)
  + Client 'shop-web'
Dry run: 1 change(s) pending.
kcc:shop@dev> realm import
...
? Apply these 1 change(s) to dev? [y/N]: y
✔ Realm 'shop' imported on dev: 1 change(s) applied
```

The values of the placeholders come from `--var <name>=<value>`, the session, `KCC_VAR_<name>`, the default of the placeholder, or a question. In a script:

```bash
KCC_DEV_SECRET=... KCC_VAR_shopSecret=... java -jar keycloak-config-cli.jar --run.operation=SHELL \
  --shell.root=./realms --shell.realm=shop --shell.target=dev --shell.command="realm import --apply"
```

Without `--apply`, a script writes nothing (`Nothing written: run again with --apply`). In script mode, `realm dry-run` ends with exit code `10` when changes are pending.

**Extract a realm made by hand** into a new folder, then check at once that the files match:

```text
kcc@dev> realm extract shop
✔ Realm 'shop' extracted to shop/: 00-realm.yaml, 20-clients.yaml, 30-roles.yaml, 40-groups.yaml
...
kcc:shop@dev> realm dry-run
...
Dry run: no change pending.
```

Read the files before committing them: secrets become placeholders by a rule, not a certainty.

**Find the spelling of a setting changed in the console.** Change it in the admin console of the development Keycloak, then ask the shell how the files write it:

```text
kcc:shop@dev> client diff shop
Client 'shop' on dev, compared with the files of 'shop':
In Keycloak, not in the files:
  frontchannelLogout: true
Not compared:
  secret (a secret)
```

Copy the key into `20-clients.yaml`. `role diff`, `group diff` and `realm diff` do the same; the `diff` commands write nothing.

**Know the limits**: secrets Keycloak hides (SMTP password, identity provider secrets, LDAP bind credential) are not compared, some realms show one change on the first dry run after an extraction, service accounts are not extracted. See [Known limits](../advanced/shell-connected-mode.md#known-limits).

Reference: [Connecting to Keycloak](../advanced/shell-connected-mode.md#targets), [The connected mode end to end](../advanced/shell-connected-mode.md#the-connected-mode-end-to-end), [Commands](../reference/shell-commands.md#connecting-to-keycloak).

## 8. The day-to-day workflow

1. **Change on a development Keycloak.** Edit the files with the shell or by hand, and try them with `realm dry-run` and `realm import` on your local or development target. When a setting is easier to find in the admin console, change it there and copy it into the files with `client diff`.
2. **Commit the files.** Git holds the only truth; values that differ per environment and every secret are placeholders.
3. **Open a merge request.** The pipeline runs a dry run against each environment and shows the report: the review covers the files and what they would change, deletions first.
4. **Merge.** The pipeline imports to qualification, then to production, with the secrets of each environment.
5. **Never touch production by hand.** Production changes only through the pipeline; the shell and its `kcc-targets.yaml` never declare it. A scheduled dry run on the main branch that ends with `10` reveals a change made outside the files.

## 9. Troubleshooting

The log says why a run failed, for example `Import failed (KEYCLOAK_UNAVAILABLE): ...`.

| Symptom | Cause and fix |
|---|---|
| Exit `2`, the log names an unbound property at startup | An unknown `import.*` or `keycloak.*` property, often an option removed in 7.0.0 (`import.managed.*`, `import.parallel`, `import.var-substitution.*` ...) or a typo. Remove it; see [Migrating to 7.0.0](../advanced/migration-7.md) |
| Exit `2`, `Undefined variable 'x' in file '...' at line n` | Give `--import.mustache.variables.x=...` or `KCC_VAR_x`, or a default `{{x:default}}`. Check the case of the name (see [journey 3](#3-variables-and-secrets)) |
| Exit `2`, `No files matching '...'` | `import.files.locations` matches nothing: check the path and quote the pattern |
| Exit `2`, other messages | An invalid import file, or a reference to something that does not exist (a group giving an undefined role ...). The message names it |
| Exit `3` | Keycloak cannot be reached or answers too slowly: check `keycloak.url` (with its web context), the network or `keycloak.http-proxy`; raise `keycloak.read-timeout`; add `keycloak.availability-check.enabled=true` when Keycloak is starting. Retry |
| Exit `4` | Keycloak refused: wrong user or password, wrong `keycloak.login-realm` or client, missing admin rights, or a configuration Keycloak rejects. The message gives Keycloak's answer |
| Exit `10` | Not an error: a dry run found changes. Read the report |
| `{{name}}` appears as such in Keycloak | `import.mustache.enabled=true` was not set |
| A resource disappeared after an import | Its type is declared in the files and no file declares it. Add it to the files, or protect it with `protectedResources` |
| Shell: `Variable 'x' has no value: give it with --var x=… or KCC_VAR_x` | Script mode cannot ask: give the value |
| Shell: `Run 'realm format' first: <file>` | Run `realm format` once, commit, then go on |
| Shell: exit `2` at launch about `kcc-targets.yaml` | A secret written in the file, an unknown field or a missing `url`/`user`: the message names the target and the field |

Increase the detail with `--logging.level.keycloak-config-cli=debug`. Do not share a log taken with `logging.level.realm-config=trace` or `logging.level.http=debug`: they show the configuration, secrets included.

Reference: [Exit Codes](../reference/exit-codes.md), [shell exit codes](shell-basics.md#exit-codes).
