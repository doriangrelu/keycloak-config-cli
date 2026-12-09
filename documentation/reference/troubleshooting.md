# Troubleshooting

The log says why a run failed, for example `Import failed (KEYCLOAK_UNAVAILABLE): ...`, and the [exit code](exit-codes.md) says what kind of failure it is.

| Symptom | Cause and fix |
|---|---|
| Exit `2`, the log names an unbound property at startup | An unknown `import.*` or `keycloak.*` property, often an option removed in 7.0.0 (`import.managed.*`, `import.parallel`, `import.var-substitution.*` ...) or a typo. Remove it; see [Migrating to 7.0.0](../advanced/migration-7.md) |
| Exit `2`, `Undefined variable 'x' in file '...' at line n` | Give `--import.mustache.variables.x=...` or `KCC_VAR_x`, or a default `{{x:default}}`. Check the case of the name (see [Giving the values](../advanced/templating.md#giving-the-values)) |
| Exit `2`, `No files matching '...'` | `import.files.locations` matches nothing: check the path and quote the pattern |
| Exit `2`, other messages | An invalid import file, or a reference to something that does not exist (a group giving an undefined role ...). The message names it |
| Exit `3` | Keycloak cannot be reached or answers too slowly: check `keycloak.url` (with its web context), the network or `keycloak.http-proxy`; raise `keycloak.read-timeout`; add `keycloak.availability-check.enabled=true` when Keycloak is starting. Retry |
| Exit `4` | Keycloak refused: wrong user or password, wrong `keycloak.login-realm` or client, missing admin rights, or a configuration Keycloak rejects. The message gives Keycloak's answer |
| Exit `10` | Not an error: a dry run found changes. Read the report |
| `{{name}}` appears as such in Keycloak | `import.mustache.enabled=true` was not set |
| A resource disappeared after an import | Its type is declared in the files and no file declares it. Add it to the files, or protect it with `protectedResources`, see [How It Works](../getting-started/how-it-works.md) |
| The roles of a group were removed after an import | A declared group has exactly the role mappings the files give it, and a client absent from its `clientRoles` loses all its roles there. List every role to keep under the group |
| A user removed from the files is still in Keycloak | Users are never deleted. Declare the user with `enabled: false`, or delete it in Keycloak |
| The `defaultRole` of an export has no effect | The import never applies the top-level `defaultRole` key: declare a `roles.realm` entry named `default-roles-<realm>` with its composites, see [Default Roles](resources/roles.md#default-roles) |
| A resource was not deleted | Its type is declared in no file of the realm, or it is protected: a user, a resource Keycloak creates itself, or a `protectedResources` match |
| Shell: `Variable 'x' has no value: give it with --var x=… or KCC_VAR_x` | Script mode cannot ask: give the value |
| Shell: `Run 'realm format' first: <file>` | Run `realm format` once, commit, then go on |
| Shell: exit `2` at launch about `kcc-targets.yaml` | A secret written in the file, an unknown field or a missing `url`/`user`: the message names the target and the field |

Increase the detail with `--logging.level.keycloak-config-cli=debug`. Do not share a log taken with `logging.level.realm-config=trace` or `logging.level.http=debug`: they show the configuration, secrets included.
