# Templating with Mustache

You need this page when the same files must be imported in several environments, or hold secrets. The values that differ (host names, redirect URIs, secrets) become [Mustache](https://mustache.github.io/) placeholders, and get their value when keycloak-config-cli runs, where it runs, never in Keycloak.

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

```bash
export KCC_VAR_shopApiSecret="$SHOP_API_SECRET"   # the name as written in the placeholder, case included

java -jar keycloak-config-cli.jar \
  --import.files.locations='./realms/shop/*' \
  --import.mustache.enabled=true \
  --import.mustache.variables.shopUrl=https://shop.example.org
```

- `{{name}}` takes the value of the variable; `{{name:default}}` falls back to `default`.
- Put a placeholder inside double quotes, so that any value stays valid YAML or JSON.
- Templating is **off by default**: existing files may contain `{{`, for example in message bundles or themes, and must not be interpreted unless you ask for it. Without `import.mustache.enabled=true`, `{{shopApiSecret}}` is sent to Keycloak as it is.
- A variable with neither a value nor a default fails the run with exit code `2`, before anything is changed.
- **Secrets come from the environment, never from the files**: `KCC_VAR_shopApiSecret` gives `{{shopApiSecret}}` its value, so the secret appears neither in the files nor in the command line. In a CI pipeline, store the secrets in the secret store of the tool, per environment, and expose them as environment variables of the job. The dry run report and the logs never show a value.

Mustache is the only template engine of keycloak-config-cli. The former `$(...)` variable substitution has been removed: see [Migrating from `$(...)`](#migrating-from--variable-substitution). To import a file in one environment only, see [Environment-Specific Files](environment-files.md); the variable named by `import.environment.variable` chooses those files.

## Giving the values

| Property | Environment Variable | Default | Description |
|----------|---------------------|---------|-------------|
| `import.mustache.enabled` | `IMPORT_MUSTACHE_ENABLED` | `false` | Render the import files as Mustache templates |
| `import.mustache.variables.<name>` | `IMPORT_MUSTACHE_VARIABLES_<NAME>` | - | Value of the variable `{{name}}` |
| - | `KCC_VAR_<name>` | - | Value of the variable `{{name}}` when `import.mustache.variables.<name>` is not given; the name is matched as written on Linux and macOS (Windows ignores the case of environment names) |

The order is: `import.mustache.variables.<name>` (arguments, configuration file, `IMPORT_MUSTACHE_VARIABLES_*`), then `KCC_VAR_<name>`, then the default value `{{name:default}}`. An empty value (`KCC_VAR_name=`) is a value. No other environment variable is read: `{{HOME}}` stays undefined. Without `import.mustache.enabled=true`, nothing is read. The interactive shell reads the same variables.

**`KCC_VAR_<name>`.** The name is the one written in the placeholder, capitals included: `KCC_VAR_shopSecret` sets `{{shopSecret}}`, while `KCC_VAR_shopsecret` does not on Linux and macOS (on Windows environment variable names ignore case, so it does there). This is the way to pass a camelCase variable, a secret for instance, from the environment. In a CI job:

```yaml
env:
  IMPORT_MUSTACHE_ENABLED: "true"
  KCC_VAR_shopSecret: ${{ secrets.SHOP_SECRET }}
```

**`IMPORT_MUSTACHE_VARIABLES_<NAME>`.** Environment variable names are upper-case, so the variable is bound lower-cased: `IMPORT_MUSTACHE_VARIABLES_HOST` defines `{{host}}`, and `IMPORT_MUSTACHE_VARIABLES_SHOPAPISECRET` sets `{{shopapisecret}}`, not `{{shopApiSecret}}`. Use it for single-word, lower-case names only; when a name contains capitals, dashes or underscores (`realmName`, `realm-name`), give it as a command line argument, in a configuration file, or as `KCC_VAR_<name>`.

**In a Spring configuration file** (`application.yaml`):

```yaml
import:
  mustache:
    enabled: true
    variables:
      host: sso.example.com
      realmName: my-realm
```

**From an environment variable of your choice.** A Spring property can itself reference an environment variable, which keeps secrets out of the command line history and lets you choose the variable name:

```bash
java -jar keycloak-config-cli.jar \
  --import.mustache.enabled=true \
  --import.mustache.variables.secret='${CLIENT_SECRET}' \
  --import.files.locations=/config/realm.json
```

> **Note**: In a shell, quote `${CLIENT_SECRET}` with single quotes to let Spring resolve it, or leave it unquoted to let the shell expand it. Both give the same value.

## Using variables

### Values and default values

`{{name}}` is replaced by the value of the variable. `{{name:default}}` uses `default` when the variable is not defined:

```yaml
realm: "{{realmName:my-realm}}"
attributes:
  frontendUrl: "{{url:https://sso.example.com:8443}}"
```

The default value is everything after the first colon: it may contain colons, dots and slashes, but not `}}`.

### Undefined variables

A variable that is neither defined nor given a default **fails the import**, with exit code `2` (invalid configuration, see [Exit Codes](../reference/exit-codes.md)). The message names the variable, the file and the line:

```
Undefined variable 'secret' in file 'realm.json' at line 12: set import.mustache.variables.secret or KCC_VAR_secret, or give it a default value with {{secret:default}}
```

An undefined variable is never replaced by an empty value: an empty secret or redirect URI is worse than an error.

The whole file is rendered, YAML comments included: a placeholder written in a comment, such as `# {{secret}} comes from the vault`, must be defined too. Describe variables in comments without the braces.

### Escaping

Values are escaped as the content of a double-quoted string, which is the same in JSON and in YAML:

| Character in the value | Written as |
|------------------------|------------|
| `"` | `\"` |
| `\` | `\\` |
| Line break | `\n` |
| Other control characters | `\uXXXX` |

HTML is **not** escaped: `&` and `<` are kept as they are.

So a value containing quotes, backslashes or line breaks neither breaks the file nor changes its meaning, provided the placeholder is inside a double-quoted string:

- in JSON, always put the placeholder inside quotes: `"secret": "{{secret}}"`;
- in YAML, use a double-quoted scalar when the value may contain quotes, backslashes or line breaks: `secret: "{{secret}}"`.

### Numbers and booleans

Digits and `true`/`false` are not changed by escaping, so a placeholder can stand for a number or a boolean outside quotes:

```json
{
  "notBefore": {{notBefore:600}},
  "verifyEmail": {{verifyEmail:false}}
}
```

### Unescaped values

`{{{name}}}` (triple mustache) inserts the value as it is, without escaping. Use it to inject a fragment of JSON or YAML, for example a whole object:

```json
{
  "browserSecurityHeaders": {{{headers}}}
}
```

```bash
--import.mustache.variables.headers='{"xFrameOptions": "DENY"}'
```

The value must then be valid in the file where it is inserted.

### Keycloak placeholders

Keycloak's own placeholders, such as `${role_uma_authorization}` in a description or a display name, are left untouched.

## Migrating from `$(...)` variable substitution

The `$(...)` substitution and its properties (`import.var-substitution.enabled`, `.nested`, `.undefined-is-error`, `.prefix`, `.suffix`, and the `IMPORT_VARSUBSTITUTION_*` environment variables) have been removed. A configuration that still sets `import.var-substitution.*` fails at startup with an unknown property error.

| Before | After |
|--------|-------|
| `import.var-substitution.enabled=true` | `import.mustache.enabled=true` |
| `$(env:HOST)` | `{{host}}`, with `--import.mustache.variables.host='${HOST}'` or the environment variable `IMPORT_MUSTACHE_VARIABLES_HOST` |
| `$(sys:my.property)` | `{{myProperty}}`, with `--import.mustache.variables.myProperty=...` |
| `$(file:UTF-8:/run/secrets/secret)` | No direct equivalent, see below |
| `$(property.name)` (Spring property) | `{{name}}`, with `--import.mustache.variables.name='${property.name}'` |
| `$(VAR:-default)` | `{{var:default}}` |

To read a value from a file, either read it in the shell:

```bash
--import.mustache.variables.secret="$(cat /run/secrets/secret)"
```

or use Spring's [configtree](https://docs.spring.io/spring-boot/reference/features/external-config.html#features.external-config.files.configtree), which exposes each file of a directory as a property named after the file:

```bash
java -jar keycloak-config-cli.jar \
  --spring.config.import=configtree:/run/secrets/ \
  --import.mustache.enabled=true \
  --import.mustache.variables.secret='${secret}' \
  --import.files.locations=realm.json
```

Other differences to check while migrating:

- An undefined variable without default is always an error; there is no option to replace it with an empty value.
- Placeholders in JSON must be inside double quotes, unless the value is a number or a boolean, or you use `{{{name}}}`.
- Keycloak placeholders such as `${role_uma_authorization}` no longer need to be escaped.
