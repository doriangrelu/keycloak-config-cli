# Sample: keycloak-config-cli against a real Keycloak

A throwaway Keycloak 26.5.3 in Docker, a few import files, and scripts that run the CLI and check, for each scenario, its exit code and what changed in Keycloak.

## Requirements

- Docker with Compose v2
- Bash (Linux, macOS, or Git Bash on Windows)
- The JAR of keycloak-config-cli, built from the root of the repository:

  ```bash
  ./mvnw clean package -DskipTests
  ```

The CLI runs in a container built from that JAR (`sample/Dockerfile`), so no Java is needed to run the scenarios. Keycloak is available on <http://localhost:18080> with the test account `admin` / `admin`: never reuse it elsewhere.

## Run Everything

```bash
./sample/scripts/run-all.sh          # every scenario, then Keycloak is stopped and removed
./sample/scripts/run-all.sh --keep   # same, Keycloak keeps running to look at the result
```

The run ends with the number of checks passed or failed, and exits with `0` when all of them passed.

## Run One Scenario

Start Keycloak once, then run the scenarios in order: each one starts from the state the previous one left.

```bash
./sample/scripts/00-up.sh
./sample/scripts/01-dry-run-new-realm.sh
./sample/scripts/02-import.sh
...
./sample/scripts/99-down.sh
```

| Script | What it checks |
|--------|----------------|
| `00-up.sh` | Starts Keycloak, builds the CLI image, deletes the `sample`, `shelled`, `reorganized`, `connected`, `handmade`, `diffed`, `fromenv`, `hardened`, `to-harden`, `qua-store` and `prod-store` realms of a previous run, empties `shell/work` |
| `01-dry-run-new-realm.sh` | A dry run on a missing realm plans everything as creations, exits with `10` and writes nothing |
| `02-import.sh` | The first import creates clients, roles, a group and a user; template variables are rendered, default values included |
| `03-idempotent.sh` | Importing the same files again: the dry run reports no change (`0`) |
| `04-manual-change-undone.sh` | A change made by hand in Keycloak shows up in the dry run and is undone by the next import |
| `05-cleanup-and-protection.sh` | What the files no longer declare is deleted; users, built-in resources and protected resources are kept; a rule restricted to clients does not protect a role of the same name |
| `06-undefined-variable.sh` | An undefined template variable fails with `2`, names the variable, and changes nothing |
| `07-invalid-protection.sh` | An invalid regular expression in `protectedResources` fails with `2` and changes nothing |
| `08-removed-option.sh` | Options removed in 7.0.0 (`import.parallel`, `import.managed.*`) are refused at startup with `2` |
| `09-keycloak-unreachable.sh` | An unreachable Keycloak gives `3` |
| `10-shell-create-and-import.sh` | The shell creates a realm in script mode (`shell.script`): two clients, a realm role, a client role, a group and a subgroup; the written files are then imported, and Keycloak holds what the shell described, PKCE included |
| `11-shell-rule-refusal.sh` | The shell refuses a client with a `*` redirect URI: exit code `2`, the rule `client.redirect-uris.no-wildcard` is named, no clients file is written |
| `12-shell-reorganize.sh` | The shell splits a monolithic realm export (`shell/monolithic/realm-export.yaml`, copied in `shell/work/reorganized`) with `realm reorganize --apply` into `00-realm`, `20-clients`, `30-roles`, `40-groups` and `50-links`; the files are imported, Keycloak holds the clients, roles, group, user and default group, and a dry run then reports no change |
| `13-shell-connected-import.sh` | The shell connects to the sample Keycloak (target `sample`, password in `KCC_SAMPLE_PASSWORD`): `realm dry-run` of the realm `connected` created by the shell lists the pending changes and exits with `10`, `realm import --apply` creates the client, the role and the group, and a new dry run reports no change |
| `14-shell-extract.sh` | A realm `handmade` is made with the admin API (a confidential client with a secret, a public client, a realm role, a client role, a group with roles, `loginWithEmailAllowed` turned off); in one shell session, `realm extract handmade`, `realm dry-run` (the secret of the client comes from the memory of the session) reports no change, and `realm import --apply` has nothing to import; the secret of the client is in no extracted file and Keycloak keeps it |
| `15-shell-diff.sh` | The realm `diffed`, created and imported by the shell, is changed in Keycloak (front-channel logout, a redirect URI); `client diff console` lists the change, `realm import --apply` brings the redirect URIs back to the files, and `client diff console` no longer lists a difference (the front-channel logout stays under `In Keycloak, not in the files`: the import keeps what the files do not write) |
| `16-import-environment-variables.sh` | Template variables with no value in the files come from `KCC_VAR_<name>` environment variables, name kept as written (`KCC_VAR_appSecret` for `{{appSecret}}`): the import exits with `0` and Keycloak holds the redirect URI and the client secret; without `KCC_VAR_appSecret` it exits with `2` and the message names it |
| `17-shell-hardened-realm.sh` | The shell creates the realm `hardened` and the client `portal` (type `spa`) in script mode (`shell/hardened.kcc`); `realm import --apply` imports them on the sample Keycloak, which then holds the values written by the built-in rules (brute force protection, password policy, refresh token rotation, events, default client scopes and default role without `offline_access`, `web-origins` and `uma_authorization`; for the client, no full scope, a lightweight access token, PKCE `S256`), and a dry run reports no change; `realm open legacy` on a realm written by hand (`shell/legacy`, never imported) lists the rules it still has to fix |
| `18-import-environment-files.sh` | The same folder (`realms/environment-files`) is imported with `import.environment.variable=env`: in `qua`, the realm `qua-store` gets the client of `20-clients.qua.yaml` and the misspelled `20-clients.qa.yaml` is shown as skipped; in `prod`, the realm `prod-store` gets only the common client and both environment files are shown as skipped; without a value for `env` the import exits with `2` and names `KCC_VAR_env`; the connected shell's `realm dry-run --var env=prod` shows the skipped file and no change |
| `19-shell-realm-folders.sh` | The shell sees realm folders only: with a root that holds `bin/` (no realm file) and `shop/`, `realm list` shows `shop` alone; a root that is itself the folder of one realm (`shell/single-realm`, copied with `kcc-targets.yaml`) is opened at start (`Opened the realm folder 'single'`), `realm dry-run` plans the realm `single` (exit code `10`) without reading `kcc-targets.yaml` as a realm file, and `realm create` is refused with `2` and says to start the shell on the parent folder |
| `20-shell-realm-sub-folders.sh` | A realm folder owns its sub-folders (`shell/sub-folders`: `clients/`, `roles/`): `realm dry-run` reads the files of the sub-folders (the client of `clients/20-web.yaml` and the role of `roles/30-roles.yaml` are in the plan, exit code `10`); in `prod`, the file `clients/09-test.qua.yaml` is shown as skipped by its path and its client is not in the plan; a copy of the folder with a file of another realm in `other/` is refused with `2` and the message `declare different realms` |
| `23-shell-rules-fix.sh` | `rules fix` on the realm written by hand `shell/to-harden` (a `custom` client with the implicit flow and a `*` redirect URI): without `--apply` the plan is shown and nothing is written; `rules fix --apply` writes the fixes (`type: custom -> spa`); a second `rules fix --apply` adds what the first one made possible (PKCE, failure factor); `rules check` then lists the two redirect URI findings, left by hand; `realm import --apply` gives Keycloak `bruteForceProtected: true` and `implicitFlowEnabled: false`; the script `shell/rules-fix.kcc` writes the same files in one session |
| `99-down.sh` | Stops Keycloak and removes its data |

## Run the CLI by Hand

The import files of the scenarios are in `realms/`, mounted in `/config` in the CLI container. Any option of the CLI can be added after the service name:

```bash
cd sample
docker compose up -d --wait keycloak
docker compose run --rm cli \
  "--import.files.locations=/config/initial/*" \
  --import.mustache.enabled=true \
  --import.mustache.variables.appUrl=https://app.example.org \
  --import.dry-run=true
echo "exit code: $?"
```

On Git Bash, set `MSYS_NO_PATHCONV=1` first, or `/config/...` is turned into a Windows path.

| Directory | Content |
|-----------|---------|
| `realms/initial` | First version of the `sample` realm, with template variables and protection rules |
| `realms/cleanup` | Second version: a client, a role and a user are no longer declared |
| `realms/undefined-variable` | Uses a template variable without value nor default |
| `realms/invalid-protection` | A protection rule with an invalid regular expression |
| `realms/environment-files` | One realm for every environment (`{{env}}-store`): a common clients file, a `qua` file and a misspelled `qa` file |

Mustache renders the whole file, comments included: a placeholder written in a YAML comment must be defined too.

## The Shell Scenarios

`shell/` is mounted in `/shell` in the CLI container. `shell/create-realm.kcc`, `shell/refused.kcc`, `shell/reorganize.kcc` and `shell/hardened.kcc` are [shell scripts](../documentation/getting-started/shell-basics.md#script-mode); the shell writes the realms it creates in `shell/work` (the shell root, ignored by git, emptied by `00-up.sh`). Run the shell by hand with the same options:

```bash
cd sample
docker compose run --rm cli --run.operation=SHELL --shell.root=/shell/work --shell.script=/shell/create-realm.kcc
```

`shell/legacy` holds a realm file written by hand, copied in `shell/work/legacy` by scenario 17 to show what `realm open` reports on a realm that does not write the hardened values.

The files written in `shell/work/shelled` contain template variables (`appUrl`, `shopSecret`) that the import of `10-shell-create-and-import.sh` gives.

The monolithic export of `12-shell-reorganize.sh` is already formatted, so `realm reorganize` accepts it as it is. For a raw export of Keycloak, see [`realm reorganize`](../documentation/reference/shell-commands.md#realm-reorganize).

### The target of the sample

`shell/kcc-targets.yaml` declares the target `sample` (`http://keycloak:8080`, user `admin`), copied in `shell/work` by the connected scenarios. It holds no password: the scenarios give the one of the test account through the environment of the container (`docker compose run -e KCC_SAMPLE_PASSWORD=admin cli ... --shell.target=sample`).

The connected scenarios (13 to 15) follow the [connected mode](../documentation/advanced/shell-connected-mode.md#targets) of the shell: `connect`, `realm dry-run` and `realm import`, `realm extract`, then `client diff` after a change made in Keycloak. `shell/connected-import.kcc` and `shell/diffed.kcc` write the realms `connected` and `diffed` offline; `shell/extract-handmade.kcc` runs `realm extract`, `realm dry-run` and `realm import --apply` in one session, so that the secret of the client read by the extraction stays in its memory. To follow the same path by hand, open an interactive session connected to the sample Keycloak while it runs (after `00-up.sh`, or `run-all.sh --keep`, which leaves the realm `handmade` of scenario 14):

```bash
cd sample
cp shell/kcc-targets.yaml shell/work/
docker compose run --rm -e KCC_SAMPLE_PASSWORD=admin cli --run.operation=SHELL --shell.root=/shell/work --shell.target=sample
```

The outputs of the [end-to-end walkthrough](../documentation/advanced/shell-connected-mode.md#the-connected-mode-end-to-end) of the documentation come from these scenarios.
