# Dry Run and CI

A dry run shows what an import would change in Keycloak, without changing anything: the [first import](../getting-started/first-import.md#3-preview-the-changes) shows the basics. This page gives the details of the report, and how to run keycloak-config-cli in a CI pipeline: a dry run on every merge request, the import on the main branch.

## Running a dry run

```bash
java -jar keycloak-config-cli.jar \
  --keycloak.url=http://localhost:8080 \
  --keycloak.user=admin \
  --keycloak.password=admin \
  --import.files.locations='/config/*' \
  --import.dry-run=true
```

The import files are read and compared with Keycloak as in a real import, including the clean phase: resources the import would delete are listed too. Nothing is written to Keycloak.

## Properties

| Property | Environment variable | Default | Description |
|---|---|---|---|
| `import.dry-run` | `IMPORT_DRYRUN` | `false` | Plan the changes without applying them |
| `import.dry-run-format` | `IMPORT_DRYRUNFORMAT` | `text` | Format of the report: `text` or `json` |
| `import.dry-run-report-file` | `IMPORT_DRYRUNREPORTFILE` | - | File the report is also written to |

## Report

The report lists, realm by realm, the resources to create (`+`), update (`~`) and delete (`-`). An update lists the fields it changes.

```text
Realm 'my-realm': 4 change(s)
  ~ Realm settings 'my-realm' (displayName)
  ~ Client 'app' (redirectUris)
  + Realm role 'writer'
  - Group '/team'
Dry run: 4 change(s) pending.
```

The same report as JSON, with `--import.dry-run-format=json`:

```json
{
  "pendingChanges" : 4,
  "realms" : [ {
    "realm" : "my-realm",
    "changes" : [ {
      "type" : "REALM_SETTINGS",
      "label" : "Realm settings",
      "key" : "my-realm",
      "change" : "update",
      "fields" : [ "displayName" ]
    }, {
      "type" : "CLIENT",
      "label" : "Client",
      "key" : "app",
      "change" : "update",
      "fields" : [ "redirectUris" ]
    }, {
      "type" : "REALM_ROLE",
      "label" : "Realm role",
      "key" : "writer",
      "change" : "create",
      "fields" : [ ]
    }, {
      "type" : "GROUP",
      "label" : "Group",
      "key" : "/team",
      "change" : "delete",
      "fields" : [ ]
    } ]
  } ]
}
```

The report never shows field values: a changed secret, password or credential is listed by its name only.

## Secrets Keycloak hides

Keycloak never gives back some secrets: it answers `**********` instead of the SMTP password of a realm (`smtpServer.password`), the secret of an identity provider (`config.clientSecret`, and any other entry of its `config` Keycloak hides) or the bind credential of an LDAP user storage (`config.bindCredential`, and any other entry of a component `config` Keycloak hides). The import cannot compare these values with the files, so:

- such a value alone is never a change: importing the same files twice changes nothing;
- when its element is updated for another reason, the value of the files is sent with the update, and is not listed among the changed fields;
- the report notes each such value the files declare, on its own line and without its value, and it does not count as a pending change (exit code `0` when nothing else changes):

```text
Realm 'my-realm': 0 change(s)
  (not compared: smtpServer.password of Realm settings 'my-realm', Keycloak hides it)
  (not compared: config.clientSecret of Identity provider 'google', Keycloak hides it)
Dry run: no change pending.
```

In the JSON report, the realm lists them under `notCompared`, absent when there is none:

```json
"notCompared" : [ {
  "type" : "IDENTITY_PROVIDER",
  "label" : "Identity provider",
  "key" : "google",
  "field" : "config.clientSecret"
} ]
```

To change such a secret alone, change it in Keycloak, or change another value of its element in the same import.

## Exit code

| Code | Meaning |
|---|---|
| `0` | No change is pending: Keycloak matches the import files |
| `10` | Changes are pending |
| other | The dry run failed, as a real import would: see [Exit Codes](../reference/exit-codes.md) |

## In a CI pipeline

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

The report file holds the report alone, without the logs of the run: it is the one to parse. To check that Keycloak has not drifted from the files, run a scheduled dry run on the main branch and fail on `10`:

```bash
set +e
java -jar keycloak-config-cli.jar \
  --import.files.locations='/config/*' \
  --import.dry-run=true \
  --import.dry-run-format=json \
  --import.dry-run-report-file=dry-run.json
status=$?
set -e

case $status in
  0) echo "Keycloak matches the import files" ;;
  10) echo "Changes pending:"; cat dry-run.json; exit 1 ;;
  *) echo "Dry run failed with exit code $status"; exit $status ;;
esac
```

**What to do with each exit code:**

| Code | Meaning | In the pipeline |
|---|---|---|
| `0` | Success; for a dry run, nothing to change | Go on |
| `1` | Unexpected error | Fail; read the stack trace in the log |
| `2` | Invalid configuration: an import file, a property, a missing variable, a reference to a missing resource | Fail; fix the files or the job |
| `3` | Keycloak unreachable or too slow to answer | Retry later |
| `4` | Keycloak refused: wrong credentials, missing rights, rejected or conflicting configuration | Fail; check the account and the configuration |
| `10` | Dry run only: changes are pending | On a merge request, expected: show the report. In a scheduled check of the main branch, it means someone changed Keycloak by hand: fail and investigate |

## The day-to-day workflow

1. **Change on a development Keycloak.** Edit the files with the shell or by hand, and try them with `realm dry-run` and `realm import` on your local or development target (see [the connected mode](shell-connected-mode.md)). When a setting is easier to find in the admin console, change it there and copy it into the files with `client diff`.
2. **Commit the files.** Git holds the only truth; values that differ per environment and every secret are [placeholders](templating.md).
3. **Open a merge request.** The pipeline runs a dry run against each environment and shows the report: the review covers the files and what they would change, deletions first.
4. **Merge.** The pipeline imports to qualification, then to production, with the secrets of each environment.
5. **Never touch production by hand.** Production changes only through the pipeline; the shell and its `kcc-targets.yaml` never declare it. A scheduled dry run on the main branch that ends with `10` reveals a change made outside the files.

## Limits

- **Realm to create:** when the realm does not exist yet, everything the import declares is listed as a creation. Nothing can be read from a realm that does not exist.
- **Changes that depend on earlier ones:** a type planned after another one does not see the earlier changes, since they are not applied.
- **Hidden secrets:** a secret Keycloak hides is not compared (see above): a change of that secret alone is neither shown nor applied.
- **Client authorization:** an authorization whose resources or policies name Keycloak objects through placeholders (`client.resource.$my-client`, as in the fine-grained permissions of `realm-management`) is always listed as an update: the placeholders are resolved only when they are applied. Any other client authorization is listed only when it differs; one was once listed as an update right after a `realm extract` without a cause found.
