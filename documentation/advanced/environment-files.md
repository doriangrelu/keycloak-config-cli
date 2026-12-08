# Environment-Specific Files

The same files serve every environment, and the values that change (host names, secrets) are [Mustache variables](templating.md). Some resources, though, exist in one environment only: test clients in `qua`, a monitoring client in `prod`. Put them in a file whose name carries the environment, and that file is imported only in that environment.

## Naming

A file named `<name>.<env>.json`, `<name>.<env>.yaml` or `<name>.<env>.yml` belongs to the environment `<env>`: the segment between the last two dots of its name. It is imported only when the environment of the run is exactly `<env>`, case included (`qua` is not `QUA`). The extension may be written in any case.

A file without that segment, such as `20-clients.yaml`, has no environment and is imported everywhere. A hidden file such as `.qua.json` (nothing before the environment) is not an environment file; hidden files are skipped by default anyway.

```text
shop/
├── 00-realm.yaml          # every environment
├── 20-clients.yaml        # every environment
├── 20-clients.qua.yaml    # qua only: the test clients
└── 50-monitoring.prod.yaml  # prod only
```

## Enabling it

The environment is a Mustache variable, the one that already prefixes the name of the realm (`realm: "{{env}}-shop"`). Name it with `import.environment.variable`: there is then a single value, which cannot differ between the name of the realm and the choice of the files.

```bash
java -jar keycloak-config-cli.jar \
  --import.files.locations='./shop/*' \
  --import.mustache.enabled=true \
  --import.environment.variable=env \
  --import.mustache.variables.env=qua
```

The value comes from `import.mustache.variables.<variable>`, then from the environment variable `KCC_VAR_<variable>`, and **never from the default value of a placeholder**: `{{env:dev}}` may be written with a different default in each file, which does not make one environment. The choice of the files does not depend on `import.mustache.enabled`; the name of the realm still needs it to be rendered.

Without `import.environment.variable` nothing changes: every file is imported, whatever its name.

## Skipped files

Each file left out is shown, at the import as at the [dry run](ci-and-dry-run.md), one line per file, with the environment of the run and the one the file expects:

```text
Skipped for environment 'prod': 20-clients.qua.yaml (environment 'qua')
```

The tool knows no list of environments: any segment is an environment. These lines are how a typing error shows up, such as `20-clients.qa.yaml` for `qua`: it is skipped in every environment, and its line says so.

- A skipped file is never rendered: a variable used only in it is neither needed nor asked for.
- When every file is skipped, nothing is imported and the run ends with exit code `0`, with only the `Skipped` lines.
- Once the property is set, a dot in a file name makes it an environment file: `20-app.v2.json` belongs to the environment `v2` and is skipped everywhere else. Its `Skipped` line shows it; rename it `20-app-v2.json`.

## When the environment has no value

With the property set and no value for the variable, the import fails before anything is changed, with exit code `2`:

```text
The environment is given by the variable 'env' (import.environment.variable), which has no value: set import.mustache.variables.env or KCC_VAR_env
```

An empty value is no value. An empty `import.mustache.variables.env` is still the value given first: it hides `KCC_VAR_env`, and the run fails with the message above.

## In the shell

The [interactive shell](../getting-started/shell-basics.md) reads the same property: start it with `--import.environment.variable=env`. `realm dry-run` and `realm import` then keep only the files of the environment and show the skipped files after their first line:

```text
kcc:shop@dev> realm dry-run --var env=qua
Dry run of 'shop' on dev (https://keycloak.dev.example.org)
Skipped for environment 'qua': 20-clients.qa.yaml (environment 'qa')
Realm 'qua-shop': 1 change(s)
  + Client 'shop-test'
Dry run: 1 change(s) pending.
```

The value of the environment comes from `--var <variable>=<value>`, the session, `KCC_VAR_<variable>`, then a question, never from the default value of a placeholder; the session remembers it like the other variables. An empty `--var env=` is no value. In [script mode](../getting-started/shell-basics.md#script-mode), without a value, the command fails with exit code `2`:

```text
Variable 'env' has no value: give it with --var env=… or KCC_VAR_env
```

The confirmation of a [first declaration](../reference/shell-commands.md#the-first-declaration-on-a-connected-target) uses the same choice of files when the session already knows the environment. `realm open`, `realm show`, `variables list`, the rules, the editing commands and the `diff` commands see every file of the folder. The shell does not write environment files yet: `client create` and the other editing commands write to the common files.

## What it does not do

- The content of a file is never filtered: a file is imported whole or skipped whole.
- An environment file does not override a resource of a common file. A resource (client, role, group, client scope…) declared in both, with different content, is rejected with exit code `2`, as for any two files of a realm; use variables for the values that change.
- The settings of the realm itself (the top-level keys such as `sslRequired`, and the flow bindings of the realm) are not resources: each file applies the ones it sets, in name order, and the last file that sets a key decides. Keep them in one common file and put what changes in variables, rather than setting them in an environment file.
- There is no list of allowed environments.

## Cleanup

What the files declare is the only truth (see [Managed Resources](../getting-started/how-it-works.md)), and a resource type is cleaned only when at least one file declares it. A type declared **only** in environment files is therefore not cleaned in the other environments: in `prod`, where no file declares `clients`, the clients made by hand are kept.

To have a type cleaned everywhere, declare it in a common file, with an empty list if needed:

```yaml
# 20-clients.yaml: every environment
realm: "{{env}}-shop"
clients: []
```
