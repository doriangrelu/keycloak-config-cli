# Your First Import

Ten minutes, from an empty Keycloak to a realm managed as code: start Keycloak, write a realm file, preview the changes, apply them, change the file and apply again.

## 1. Start a local Keycloak

```bash
docker run --rm -p 8080:8080 \
  -e KC_BOOTSTRAP_ADMIN_USERNAME=admin \
  -e KC_BOOTSTRAP_ADMIN_PASSWORD=admin123 \
  quay.io/keycloak/keycloak:26.5.3 start-dev
```

## 2. Write a realm file

A realm file is a realm in the export format of Keycloak, in YAML or JSON. Keep only what you manage. Create `realms/shop/shop.yaml`:

```yaml
realm: shop
enabled: true
roles:
  realm:
    - name: customer
    - name: admin
groups:
  - name: customers
    realmRoles:
      - customer
  - name: administrators
    realmRoles:
      - admin
      - customer
clients:
  - clientId: shop-web
    publicClient: true
    redirectUris:
      - "http://localhost:3000/*"
    webOrigins:
      - "http://localhost:3000"
```

## 3. Preview the changes

A dry run computes everything a real import would do, deletions included, and writes nothing:

```bash
java -jar keycloak-config-cli.jar \
  --keycloak.url=http://localhost:8080 \
  --keycloak.user=admin \
  --keycloak.password=admin123 \
  --import.files.locations='./realms/shop/*' \
  --import.dry-run=true
```

The report gives one line per change, realm by realm, such as `+ Realm role 'customer'` or `+ Client 'shop-web'`, and ends with `Dry run: <n> change(s) pending.` `+` creates, `~` updates (with the changed fields, never their values), `-` deletes. The exit code is `0` when Keycloak already matches the files, `10` when changes are pending. Quote the pattern of `import.files.locations` so that your own shell does not expand it.

## 4. Apply them

Run the same command without `--import.dry-run=true`. It ends with exit code `0`. Open the admin console (`http://localhost:8080/admin`, `admin` / `admin123`): the realm `shop` is there, with its roles, groups and client. Run it again: nothing changes, and a new dry run says `Dry run: no change pending.`

## 5. Change the file, and apply again

Add a group, rename a redirect URI, remove the group `customers`: the next dry run lists exactly that, and the import applies it.

```text
Realm 'shop': 3 change(s)
  ~ Client 'shop-web' (redirectUris)
  + Group '/support'
  - Group '/customers'
Dry run: 3 change(s) pending.
```

**The files are the only truth.** For each resource type the files of a realm declare (its key is present, even as an empty list), what no file declares is deleted. A type whose key is absent is not touched. Users, the resources Keycloak creates itself, and [protected resources](../advanced/protected-resources.md) are never deleted. A change made by hand in the admin console on something the files declare is undone at the next import. So read the deletions of every dry run. [How It Works](how-it-works.md) explains the rule.

## Giving the options

There is no `--help` option. What the tool does is chosen with `run.operation`: `IMPORT` (the default), `NORMALIZE` or `SHELL`. Every option is a Spring Boot property, given in one of three ways:

| Way | Example |
|---|---|
| Command line argument | `--keycloak.url=http://localhost:8080` |
| Environment variable: upper case, dots become `_`, hyphens removed | `KEYCLOAK_URL=http://localhost:8080`, `IMPORT_DRYRUN=true` |
| Configuration file | `--spring.config.location=./application.yaml` |

A command line argument wins over an environment variable. Keep passwords out of the command line: use an environment variable, or files with `SPRING_CONFIG_IMPORT=configtree:/run/secrets/` (the file `/run/secrets/keycloak.password` sets `keycloak.password`). Every property is in [Configuration Properties](../reference/configuration.md).

## Laying out the files

Keep one folder per realm, split by resource type. Every file starts with the same `realm` key:

```text
realms/
└── shop/
    ├── 00-realm.yaml     realm: shop, and the settings of the realm
    ├── 20-clients.yaml   realm: shop, clients: [...]
    ├── 30-roles.yaml     realm: shop, roles: {...}
    └── 40-groups.yaml    realm: shop, groups: [...]
```

The numbers matter: the files of a realm are applied one after the other, in the order of their names, and inside a file the changes follow the order of their dependencies (roles before the groups that give them, client scopes before the clients that use them). A file that cites a role, a group or a client scope must therefore come after the file that defines it, or define it itself; only the cleanup looks at all the files of the realm together. This is the layout the [shell](shell-basics.md) writes. `import.files.locations` takes a file, an Ant pattern or a URL, several separated by commas:

```bash
--import.files.locations='./realms/shop/*'
--import.files.locations='./realms/shop/*,./realms/billing/*'
```

See [Import File Patterns](../reference/import-patterns.md).

## Next

- [How It Works](how-it-works.md): the cleanup rule, what is never deleted, the order of the changes.
- [The Shell: the Basics](shell-basics.md): write the realm files with a guided editor instead of by hand.
- Start from an existing realm: [normalize an export](../advanced/normalization.md), or [extract it with the shell](../advanced/shell-connected-mode.md#extracting-a-realm).
