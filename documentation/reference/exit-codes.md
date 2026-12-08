# Exit Codes

keycloak-config-cli returns a distinct exit code for each kind of failure, so that a pipeline can react accordingly: fix the configuration, or simply retry later.

| Code | Meaning | What to do |
|------|---------|------------|
| `0` | Success | — |
| `1` | Unexpected error | Read the logs; the full stack trace is logged |
| `2` | Invalid configuration: import file, properties, or a reference to a missing resource | Fix the configuration |
| `3` | Keycloak is unreachable or did not answer in time | Retry later |
| `4` | Keycloak refused an operation: missing rights, rejected or conflicting configuration | Check the account rights or the configuration |
| `10` | Dry run only: changes are pending (`import.dry-run=true`, or `realm dry-run` of the [shell](shell-commands.md#realm-dry-run) in script mode). A `shell.script` goes on after it, and ends with `10` when no command failed | Review the planned changes |

Exit codes are part of the public interface of the tool: they only change with a major version.

## In the shell

The [shell](../getting-started/shell-basics.md) uses the same codes, with these meanings:

| Code | Meaning |
|------|---------|
| `0` | Success, including a command that only gave advice |
| `2` | Invalid use or configuration: unknown command, option, realm, client, role, group or target; a missing answer, secret or variable value in script mode; no opened realm for an import or a `diff`, or no connection for an import, an extraction or a `diff`; an invalid or existing folder for `realm extract`; an element a `diff` finds only in the files or only on the target; an invalid import file; a change refused by the [rules](../advanced/shell-rules.md); a read-only realm; an invalid rules file or `kcc-targets.yaml`; `shell.command` with `shell.script` |
| `3` | Keycloak cannot be reached or did not answer in time (`connect`, `shell.target`, `realm dry-run`, `realm import`, `realm extract`, the `diff` commands) |
| `4` | Keycloak refused the login of the target (`connect`, `shell.target`, and any command that calls the target) or an operation of an import (`realm dry-run`, `realm import`); the target has no such realm (`realm extract`, the `diff` commands) |
| `10` | `realm dry-run` found pending changes; in a `shell.script`, the script goes on and ends with `10` when no command failed |

The other codes above apply to the cause of an unexpected failure. An invalid rules file stops the shell before the first command, whatever the command.

## Example

```bash
java -jar keycloak-config-cli.jar --import.files.locations=realm.yaml
case $? in
  0) echo "Imported" ;;
  3) echo "Keycloak unavailable, retrying later" ;;
  *) echo "Import failed" ; exit 1 ;;
esac
```

## Upgrading from 6.x

Version 6.x returned `1` for every failure. Scripts that only check for a non-zero exit code keep working.
