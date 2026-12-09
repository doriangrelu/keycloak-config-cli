# Normalization

Normalization turns a full realm export of Keycloak into a minimal import file: it keeps only what was configured, and leaves out everything Keycloak creates by itself. Use it to adopt keycloak-config-cli on an existing realm.

## How it works

1. Export the realm from Keycloak, as a file: `kc.sh export --realm my-realm --file my-realm.json`, or the partial export of the admin console.
2. keycloak-config-cli reads the export and compares it with the **reference realm** of its Keycloak version: a realm as Keycloak creates it, that nobody changed. The reference realms are shipped with keycloak-config-cli.
3. It writes one import file per realm, holding what differs from the reference.

Normalization works on files only: it never connects to Keycloak.

## Running it

```bash
java -jar keycloak-config-cli.jar \
  --run.operation=NORMALIZE \
  --normalization.files.input-locations=./exports/*.json \
  --normalization.files.output-directory=./config \
  --normalization.output-format=YAML
```

## Properties

| Property | Environment variable | Default | Description |
|---|---|---|---|
| `run.operation` | `RUN_OPERATION` | `IMPORT` | Set to `NORMALIZE` |
| `normalization.files.input-locations` | `NORMALIZATION_FILES_INPUTLOCATIONS` | - | Realm exports to normalize, with the same patterns as the import files |
| `normalization.files.excludes` | `NORMALIZATION_FILES_EXCLUDES` | - | Files to leave out |
| `normalization.files.include-hidden-files` | `NORMALIZATION_FILES_INCLUDEHIDDENFILES` | `false` | Whether hidden files are read |
| `normalization.files.output-directory` | `NORMALIZATION_FILES_OUTPUTDIRECTORY` | - | Directory of the normalized files, created when missing |
| `normalization.output-format` | `NORMALIZATION_OUTPUTFORMAT` | `YAML` | `YAML` or `JSON` |
| `normalization.fallback-version` | `NORMALIZATION_FALLBACKVERSION` | - | Reference realm to use when there is none for the version of an export |

## What is kept

| Resource | Kept |
|---|---|
| Realm settings | Only the settings that differ from the reference, attributes compared one by one. The realm name and whether it is enabled are always kept |
| Flow bindings of the realm | Only the bindings that differ |
| Clients | New clients, and clients of the reference with a value that differs. A client keeps only its differing values, plus its client id, protocol, public flag, protocol mappers, flow bindings (by alias) and authorization settings. A new client is compared with a client created with default values |
| Roles | New or changed roles, with their composites |
| Groups | A new or changed group, with the whole tree of its top-level group |
| Components (user federation, client registration policies...) | A new or changed component, with all its sub-components |
| Authentication flows | New or changed flows, built-in ones included, with the authenticator configs they use. A changed config of the reference is kept too |
| Client scopes, identity providers and their mappers, required actions, client policies and profiles, scope mappings, default client scopes, default groups | New or changed ones, whole |

Left out:

- Keycloak ids, and the `containerId` of roles.
- Key providers: they hold the keys Keycloak generated for the realm.
- The user profile, users and their credentials.
- Authentication flows that no top-level flow uses, and authenticator configs no flow uses: they are logged.
- SAML attributes that older versions of Keycloak give to OpenID Connect clients.

A resource of the reference missing from the export is logged: an import of the normalized file would not remove it.

```text
Default realm client 'broker' was deleted in exported realm 'my-realm'. It may be reintroduced during import!
```

## Reference realms

keycloak-config-cli ships reference realms for Keycloak `19.0.3`, `20.0.3`, `25.0.5`, `26.0.5` and `26.5.3`. An export is compared with the reference of its version (`keycloakVersion` of the export). When there is none:

1. the reference of `normalization.fallback-version`, when set;
2. else the closest reference: the greatest lower version of the same major version, else the lowest greater version of the same major version, else the greatest lower version.

The closer the reference, the smaller the result: a reference of another version shows the changes Keycloak made between both versions as configuration.

## After normalizing

1. Replace the values that depend on the environment, and every secret, with [placeholders](templating.md).
2. Bring the file to the layout of one folder per realm, one file per resource type, and let the shell split it. `realm format` rewrites the files in the layout of the shell without changing their content; [`realm reorganize`](../reference/shell-commands.md#realm-reorganize) moves the elements to `00-realm`, `20-clients`, `30-roles`, `40-groups` and `50-links`. It keeps no backup: commit first.

   ```bash
   mkdir -p realms/shop && mv normalized/shop.yaml realms/shop/
   git add realms/shop && git commit -m "Import the shop realm as it is"
   java -jar keycloak-config-cli.jar --run.operation=SHELL --shell.root=./realms --shell.realm=shop \
     --shell.command="realm format"
   java -jar keycloak-config-cli.jar --run.operation=SHELL --shell.root=./realms --shell.realm=shop \
     --shell.command="realm reorganize --apply"
   ```

3. Run a [dry run](ci-and-dry-run.md) against the realm the export comes from: it should plan no change, or only changes you understand.

With a development Keycloak at hand, [`realm extract`](shell-connected-mode.md#extracting-a-realm) does all of this in one step: the shell reads the realm through the admin API and writes a folder in the standard layout, with every secret already replaced by a placeholder.

## Technical details

The export and the reference realm are read into the business objects of the import, without their Keycloak ids, and compared resource by resource, by business key: name, client id, group path, alias...

- For the realm settings and the clients, a value of the reference that the export lacks is no difference: an import cannot remove it.
- The values of the configuration of a component are compared whatever their order: Keycloak does not keep it.
- Built-in flows are compared like the others, and kept when they changed.
- Executions with an invalid subflow reference (a sub-flow that is not a form flow, with an authenticator set) are logged as errors.

A warning such as the one below often appears when an export of an older Keycloak is normalized against a newer reference:

```text
Default realm required action 'webauthn-register-passwordless' was deleted in exported realm 'my-realm'. It may be reintroduced during import!
```

To look into the realm database for what normalization leaves out or reports (replace the realm names):

```sql
-- Sub-flows that no flow uses
SELECT flow.alias
FROM authentication_flow flow
JOIN realm r ON flow.realm_id = r.id
LEFT JOIN authentication_execution execution ON flow.id = execution.auth_flow_id
WHERE r.name = 'mytest'
  AND execution.id IS NULL
  AND NOT flow.top_level;

-- Authenticator configs that no execution uses
SELECT ac.alias, ac.id
FROM authenticator_config ac
LEFT JOIN authentication_execution ae ON ac.id = ae.auth_config
LEFT JOIN authentication_flow af ON ae.flow_id = af.id
JOIN realm r ON ac.realm_id = r.id
WHERE r.name = 'master' AND af.alias IS NULL
ORDER BY ac.alias;

-- Duplicate authenticator configs
SELECT alias, count(alias), r.name AS realm_name
FROM authenticator_config
JOIN realm r ON realm_id = r.id
GROUP BY alias, r.name
HAVING count(alias) > 1;

-- Executions with an invalid sub-flow reference
SELECT parent.alias, subflow.alias, execution.alias
FROM authentication_execution execution
JOIN realm r ON execution.realm_id = r.id
JOIN authentication_flow parent ON execution.flow_id = parent.id
JOIN authentication_flow subflow ON execution.auth_flow_id = subflow.id
WHERE execution.auth_flow_id IS NOT NULL
  AND execution.authenticator IS NOT NULL
  AND subflow.provider_id <> 'form-flow'
  AND r.name = 'REALMNAME';
```
