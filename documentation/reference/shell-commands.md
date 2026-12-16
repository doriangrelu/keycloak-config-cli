# Shell Commands

Every command is interactive by default: it asks what its options do not give, with numbered choices that explain themselves. The same options make a command usable in [script mode](../getting-started/shell-basics.md#script-mode). In a script, a question without an answer takes its proposal, and fails with exit code `2` (`No answer to "...": give it as an option of the command`) when it has none.

Prompts follow the same conventions everywhere: a proposal is shown as `(default: <value>)` after the question and Enter keeps it. An optional answer has a help line under its question (`Enter keeps the default · - for none`, or `Enter for none` when there is no default) and is typed on the next line, after `❯`. `-` gives no value to an optional answer or a list, and values or numbers are separated by commas. In a terminal, a numbered list is chosen with the arrow keys instead (see [Keyboard](../getting-started/shell-basics.md#keyboard)); the numbers shown in the examples below are what a script or a pipe sees. A yes or no question accepts `y` or `yes`, `n` or `no`; the capital letter of `[Y/n]` or `[y/N]` is the default.

After an element is written, the shell says where, then what the rules did:

```text
✔ Client 'shop-web' written to shop/20-clients.yaml
  Set by the rules: attributes."pkce.code.challenge.method" = S256
  [advice] client.example: ...
  [required] client.redirect-uris.no-wildcard: A redirect URI '*' lets any site receive the tokens. ... (still to fix)
  Not checked (placeholders): client.example
```

- `Set by the rules`: a default value that a [rule](../advanced/shell-rules.md) wrote.
- `[advice]`: a rule of severity `advice` is not met; the element is written anyway.
- `[required] … (still to fix)`: a required rule was already not met before your change; your change did not introduce it, so it does not block.
- `Not checked (placeholders)`: the rules that could not judge a value containing a placeholder.

The first line starts with `✔` (`OK` when the output is not UTF-8); the other symbols are `⚠` (`!`) for a warning and `✖` (`X`) for an error. In an interactive session they are also coloured, see [Colours](../getting-started/shell-basics.md#colours).

An error ends with what to do next. In an interactive terminal it is shown as `✖ <message>` in red; in a script or with `shell.command` the message is written as it is, without `Unable to run command`.

A required rule that your change would break refuses it: nothing is written and the exit code is `2`.

```text
The rules refuse this change:
- client.redirect-uris.no-wildcard: A redirect URI '*' lets any site receive the tokens. List the application's URIs.
```

## Realms

### `realm list`

Lists the realm folders of the root: the folders that hold a file declaring a `realm` key, see [Two layouts](../advanced/shell-realm-layouts.md#two-layouts). When the root is itself the folder of a single realm, it lists the name of that folder alone.

### `realm create`

Creates the folder of a realm with its `00-realm` file, and opens it. It is refused (exit code `2`) when the root of the shell is the folder of a single realm: start the shell on its parent folder. It also writes the file `30-roles` with the default role of the realm, `default-roles-<realm>` without `offline_access` and `uma_authorization` (see [the default role of the realm](../advanced/shell-rules.md#the-default-role-of-the-realm)), unless the rule `realm.default-roles.no-offline-access` is switched off or the name of the realm has a placeholder.

Since `30-roles` declares the realm roles, the next import deletes the realm roles of Keycloak that the files do not declare. That suits a new realm. For a realm that already exists in Keycloak, do not use `realm create`: use [`realm extract`](#realm-extract-realm), or check with `realm dry-run` what would be deleted.

| Option | Description |
|--------|-------------|
| `--folder` | The folder of the realm: letters, digits, `.`, `_` or `-`, starting with a letter or a digit and not ending with `.`. It must not exist yet |
| `--realm` | The name of the realm, placeholders allowed. Proposed: the folder name |
| `--format` | `yaml` or `json` |

```text
> realm create
? Folder of the realm: shop
? Name of the realm (default: shop): {{env}}-shop
? Format of the files
  1. YAML — readable, accepts comments
  2. JSON — no comment
  Number: 1
✔ Realm 'shop' created: shop/00-realm.yaml
The realm roles are declared in 30-roles.yaml: an import deletes the realm roles the files do not declare.
```

### `realm open <folder>`

Opens a realm and reports how it conforms to the rules: the disabled rules, then the elements that do not meet a rule, by file and line. Only a realm folder can be opened; a folder with no realm file is refused. When the root is the folder of a single realm, give its name or `.`.

```text
> realm open shop
✔ Realm 'shop' opened (2 clients, 3 roles, 1 groups)
Disabled rules:
  client.spa.pkce (legacy-portal): Legacy portal without PKCE support, replacement planned in 2027.
Rule findings:
  20-clients.yaml:9 shop-web
    [required] client.redirect-uris.no-wildcard: A redirect URI '*' lets any site receive the tokens. ...
```

A realm with a file that cannot be read before rendering (an unquoted placeholder) is opened read-only: the message gives the file, the line and the reason. See [Files](../advanced/shell-realm-layouts.md#placeholders).

### `realm show [--full]`

Shows the clients (with their application type), the roles (realm or client) and the groups of the opened realm, each with its file and line, then its settings and how they stand against the rules. It reads the files only, even when the shell is connected, and shows the values as written: a placeholder is not replaced.

```text
> realm show
Clients:
  shop-web (WEB_APPLICATION) — 20-clients.yaml:3
Roles:
  customer (realm) — 30-roles.yaml:4
  manager (client shop-web) — 30-roles.yaml:8
Groups:
  /team — 40-groups.yaml:3
  /team/leads — 40-groups.yaml:10
Settings:
  realm                catalog
  enabled              true
  displayName          Catalog
  smtpServer.host      smtp.example.org
  smtpServer.from      noreply@example.org
  smtpServer.password  {{smtpPassword}}
  users                1 item (--full to show them)
Rule findings:
    [required] realm.brute-force: Turn the brute force protection on: without it, passwords can be guessed.
    [advice] realm.events: Record login and admin events, to investigate an incident.
```

- `Settings:` lists every top-level key of the files of the realm except `clients`, `roles` and `groups` (which have their own lists above). An object is flattened to its keys (`smtpServer.host`). A list of objects, such as `users` or `clientScopes`, is summarised as `N items (--full to show them)`; `--full` shows it whole. An empty list is shown as `[]`.
- A secret written in a file is shown as `(hidden)`, found by the name of its key (`password`, `secret`, `token`, `bindCredential`...), also inside a list of objects with `--full`. Every text under a `credentials` key (the credentials of a user) is hidden. A placeholder (`{{smtpPassword}}`) is not a secret and is shown as written.
- A key written in several files with the same value is shown once. With different values (typically an [environment file](../advanced/environment-files.md) such as `00-realm.qua.yaml`), there is one line per value, followed by the files that carry it: `sslRequired  external  (00-realm.yaml)`, `sslRequired  none  (00-realm.qua.yaml)`.
- `Rule findings:` lists the [rules](#rules) the settings of the realm do not meet, then `Not checked (placeholders): <rules>` for the rules that a placeholder prevents from checking. A section with nothing to show is left out.
- A file that cannot be read is ignored: the realm can still be shown.

### `realm format`

Writes the files of the opened realm in the layout of the shell, without changing their content. See [Files](../advanced/shell-realm-layouts.md#realm-format). It prints `Formatted: <file>` for each file it changed, or `Already formatted`.

### `realm reorganize`

Moves the elements of the opened realm to the standard files (see [Files](../advanced/shell-realm-layouts.md#the-standard-layout)): a monolithic export or a realm split another way ends up in `00-realm`, `20-clients`, `30-roles`, `40-groups` and `50-links`. The realm must be formatted first, otherwise the command stops with `Run 'realm format' first: <file>`: a raw Keycloak export goes through `realm format`, then `realm reorganize`.

When a key is present in several files (for example `clients` in two files), the values are merged: lists are concatenated in the order of the file names, an item already present (the same client written in two files) is kept once, and a merged key loses its comments. A merged or moved value keeps the meaning the import gives it (`yes` stays true, `017` stays 15). The known limit of the layout (`authorizationSettings` that cite later elements) is described in [Files](../advanced/shell-realm-layouts.md#the-standard-layout).

| Option | Meaning |
|--------|---------|
| `--apply` | Write the moves without asking |

The command shows the plan, then asks `Apply these moves?` (default: no). In a script, where nothing answers, the question takes its default: nothing is written and the command ends with `Nothing written: run again with --apply` and the exit code `0`.

```text
> realm reorganize
Moves planned:
  clients (2)  demo.yaml -> 20-clients.yaml
  roles  demo.yaml -> 30-roles.yaml
  groups (2)  demo.yaml -> 40-groups.yaml
  users (2)  demo.yaml -> 50-links.yaml
  demo.yaml -> 00-realm.yaml (what is left)
Comments around moved elements may be lost. Commit your files first, then run a dry run after.
? Apply these moves? [y/N]: y
✔ Realm 'demo' reorganized: 5 files written, 0 removed
```

The files of the sub-folders of the realm folder are moved to the standard files at the root of the realm folder, and a sub-folder left empty is removed. A file of an environment (`clients/09-test.qua.yaml`) is never merged, moved, renamed or deleted: it stays where it is, and the command prints `Kept for its environment: <file>`.

A realm already in the standard layout prints `Nothing to move`.

What the command never does:

- It makes no backup: commit your files first, so that the change can be reviewed and undone.
- It does not guarantee the comments: the comments around a moved element may be lost, which is why you run it without `--apply` first.
- It does not merge what cannot be merged: when two files give a different value to the same key, a file writes the same top-level key twice, or a file cannot be read, the command refuses and writes nothing.

If writing a file fails (a file locked by an editor, for example), the command stops with the exit code `2` and names the files already written: restore the folder with Git (`git restore` and `git clean` on it) before running it again. A file just written is never removed.

## Clients

### `client create`

| Option | Description |
|--------|-------------|
| `--id` | The client id, placeholders allowed |
| `--name` | The name |
| `--description` | The description |
| `--type` | `spa`, `web-application`, `service` or `api` |
| `--url` | The URL of the application (`spa` and `web-application`), from which the other URLs are proposed |
| `--root-url` | The root URL, to which relative URLs are resolved |
| `--redirect-uris` | The redirect URIs, separated by commas, or `none` |
| `--post-logout-redirect-uris` | Where the application may return after a logout, separated by commas, or `none` |
| `--web-origins` | The web origins, separated by commas, or `none` |
| `--secret` | The secret as a variable such as `{{shopSecret}}`, or `none` |
| `--declare-type` | Confirm writing the first client of the realm |

The application type is the choice that matters: it sets the flows of the client, and the [rules](../advanced/shell-rules.md) can apply to it.

| Type | What it is |
|------|------------|
| `spa` | Front-end application (public client): runs in the browser, cannot keep a secret; PKCE, no client secret |
| `web-application` | Web application with a server (confidential client): logs users in, the secret stays on the server; authorization code flow |
| `service` | Service to service (client credentials): calls other services with its own rights, no user; service account with a secret |
| `api` | API (resource server): logs nobody in, checks the tokens it receives; secret for introspection |

```text
> client create
? Client id: shop-web
? Name
  Enter for none
  ❯ Shop
? Description
  Enter for none
  ❯ -
? Application type
  1. Front-end application (SPA, public client) — runs in the browser, cannot keep a secret · PKCE, no client secret
  2. Web application with a server (confidential client) — logs users in, the secret stays on the server · authorization code flow
  3. Service to service (client credentials) — calls other services with its own rights, no user · service account with a secret
  4. API (resource server) — logs nobody in, checks the tokens it receives · secret for introspection
  Number: 1
? Application URL
  1. {{shopApiUrl}} — a variable of the realm
  2. {{shopWebUrl}} — a new variable, given at import
  3. Another value — typed now: a URL, or a value with variables
  Number: 2
? Root URL (default: {{shopWebUrl}})
  Enter keeps the default · - for none
  ❯
? Base URL (default: /)
  Enter keeps the default · - for none
  ❯
? Redirect URIs (default: {{shopWebUrl}}/*)
  Enter keeps the default · - for none
  ❯
? Post logout redirect URIs (default: {{shopWebUrl}}/*)
  Enter keeps the default · - for none
  ❯
? Web origins (default: {{shopWebUrl}})
  Enter keeps the default · - for none
  ❯
✔ Client 'shop-web' written to shop/20-clients.yaml
  Set by the rules: attributes."pkce.code.challenge.method" = S256
  Set by the rules: attributes."client.use.lightweight.access.token.enabled" = true
  Set by the rules: fullScopeAllowed = false
```

The URL of a front-end application or of a web application is chosen from a list:

- the variables that start a URL of a client of the realm (`rootUrl`, `baseUrl`, `redirectUris`, `webOrigins`, post logout redirect URIs): `{{shopUrl}}/callback` and `{{shopUrl:https://shop.example.org}}` both offer `{{shopUrl}}`;
- a new variable named after the client: `shop-web` gives `{{shopWebUrl}}`, and `{{shopWebUrl2}}` when that name is already a variable of the realm. Its value is given at import, like any variable;
- another value, typed then: a URL, or a value with variables.

The other URLs are proposed from it, and each one can be changed: the root URL is the URL, the base URL is `/`, the redirect URIs and the post logout redirect URIs are `<url>/*`, and the web origins are the URL for a front-end application, none for a web application. The post logout redirect URIs are written to the attribute `post.logout.redirect.uris`, separated by `##`. The [rules](../advanced/shell-rules.md) judge these URLs as they judge the others.

In a script, `--url` gives the URL and the proposed values are taken; an option such as `--root-url` or `--post-logout-redirect-uris none` replaces one of them. A script that gives `--redirect-uris` and `--web-origins` without `--url` writes no root URL, base URL nor post logout redirect URI, as before. Without `--url`, `--root-url` is taken as the URL. A script that gives neither the URL nor both lists fails on the missing `Application URL`, as before.

A front-end application has no secret: `--secret` with a `spa` is refused (`A front-end application cannot keep a secret`). For the other types the secret is asked: a variable (recommended, the value is given at import) or none, in which case Keycloak generates it. A secret is always a variable without a default value: a value written in the file is refused. In a script, a client that is not a `spa` needs `--secret`.

The first client of a realm asks for a confirmation (`--declare-type` in a script): see [Files](../getting-started/shell-basics.md#the-first-declaration-of-a-type).

### `client edit <clientId>`

Edits a client: every question proposes the current value. The options are those of `client create`, except `--id`, `--url` and `--declare-type`, and these:

| Option | Description |
|--------|-------------|
| `--base-url` | Where Keycloak links to the application |
| `--frontchannel-logout-url` | The page the browser loads when the user logs out elsewhere; it turns the front-channel logout on |
| `--backchannel-logout-url` | Where Keycloak tells the server of the application that a user logged out |
| `--admin-url` | Where Keycloak calls the server of the application |

The URLs asked depend on the type. A front-end application is asked its root URL, base URL, redirect URIs, post logout redirect URIs, web origins and front-channel logout URL; a web application is also asked its back-channel logout URL and its admin URL. The list of variables is not proposed again: the current values are. `-` removes an optional URL. Writing a front-channel logout URL sets `frontchannelLogout: true`.

A service or an API logs nobody in through a browser: when it has redirect URIs or web origins, the command asks `Remove its redirect URIs and web origins?` instead of asking them, and keeps them unless the answer is yes. In a script nothing is removed without `--redirect-uris none` or `--web-origins none`. Changing the type rewrites the flows of the client, and the defaults of the rules for the new type are applied to the keys the client does not write. This includes every default that applies, such as `fullScopeAllowed: false` and the lightweight access token for a client written by hand without them: the command lists them as `Set by the rules:`. A client whose flows match no type (`custom`) only has its name, description and URIs edited: `--type` and `--secret` are refused for it.

### `client show <clientId> [--full]`

Shows what the files of the realm say about a client: where it is written, its fields, the other keys it writes, who refers to it and how it stands against the rules. It reads the files only, even when the shell is connected, and shows the values as written: a placeholder is not replaced.

```text
> client show shop-web
shop-web  20-clients.yaml:3
  Type           Web application
  Root URL       {{shopUrl}}
  Redirect URIs  {{shopUrl}}/*
  Web origins    +
  Secret         {{shopWebSecret}}
Other keys:
  attributes."pkce.code.challenge.method"  S256
  attributes."custom-flag"                 on
  protocolMappers                          2 items (--full to show them)
Used by:
  group /team  clientRoles."shop-web": manager  40-groups.yaml:3
  user alice   clientRoles."shop-web": manager  50-links.yaml:3
Rule findings:
    [required] client.lightweight-access-token: Use a lightweight access token: ...
```

- The first line is the identifier and its position, `file:line`. A client written in several files (`20-clients.yaml` and `20-clients.qua.yaml`) shows every position, separated by commas; the fields come from the first file.
- `Other keys:` are the keys of the client the shell does not model, with their value. A list of objects, such as `protocolMappers`, is summarised as `N items (--full to show them)`; `--full` shows it whole.
- `Used by:` lists what cites the client: groups, users, roles. A citation through a placeholder that may be this client is shown as `may cite it`.
- `Rule findings:` lists the [rules](#rules) the client does not meet. A section with nothing to show is left out.
- A client that does not exist is refused with exit code `2`.

**Secrets.** A key whose last segment ends with secret, password, private key, API key or token (`secret`, `client.secret`, `password`, `registrationAccessToken`), or ends with credential (`bindCredential`), and every text under a `credentials` key, show their value only when it is entirely a placeholder such as `{{shopWebSecret}}` (`abc{{x}}` is hidden); a value written in the file is shown as `(hidden)`. This holds for the fields, for `Other keys:` and inside the lists shown by `--full`.

### `client list`

Lists the clients with their type and place: `shop-web  spa  20-clients.yaml:9`.

### `client delete <clientId> [--apply]`

Deletes a client from the files of the realm, with everything that belongs to it and every citation that can be removed. The command shows a plan, then asks `Delete these elements?` (default: no) and writes only after a yes. With `--apply` it writes without asking. In a script, where nothing answers, the question takes its default: nothing is written and the command ends with `Nothing written: run again with --apply` and the exit code `0`.

```text
> client delete shop-web
Will be deleted:
  client shop-web                         20-clients.yaml:3
  roles of shop-web (1): manager          30-roles.yaml:8
  /team  clientRoles."shop-web": manager  40-groups.yaml:3
  alice  clientRoles."shop-web": manager  50-links.yaml:3
⚠ The clients stay declared (clients: []): at the next import, Keycloak keeps no client missing from the files.
Delete these elements? [y/N]: y
✔ Client 'shop-web' deleted: 4 files written
```

- The plan lists, with the file and line of each row in aligned columns, the client, its roles, its service account user, and each citation the command removes: the roles of groups, users and other roles that give a role of the client, and the other places that name it. A citation is removed from its list; the list stays, empty if it was the last value, and a list under a client key (`clientRoles."shop-web"`) that becomes empty is removed with its key.
- The success line counts the files written (`1 file written`, `3 files written`).
- **A type key is never removed.** The import deletes what the files no longer declare, for each type the files declare: removing `clients` would stop the cleanup of clients. When the deleted element was the last one of its type in the realm, the key stays with an empty list and a `⚠` line says so (`clients: []`, `groups: []`, `roles.realm: []`, `roles.client."<clientId>": []` for the last role of a client). Deleting a client removes the roles it owns together with their key. A client still declared in another file of the realm, such as `20-clients.qua.yaml`, is not the last one.
- **Environment files.** A client written in several files, `30-roles.yaml` and `30-roles.qua.yaml` for example, is removed from each of them, and each file is named in the plan.
- **Connected**, the plan is followed by what the next import will delete on the target, with the values the session already knows: `At the next import, these elements of Keycloak will be deleted on sample (1): client shop-web`. Nothing is asked and no value is shown. When the dry run cannot run, the line gives the reason and the command goes on. Offline, nothing is added.

**A refusal** writes nothing and ends with exit code `2`, even with `--apply`. The command lists what must be handled by hand, laid out like the plan:

```text
> client delete shop-web --apply
Client 'shop-web' cannot be deleted: handle these citations by hand first
  to-manager  config.role: shop-web.manager  50-links.yaml:7
```

A client is refused when it is cited by an identity provider mapper, by the `authorizationSettings` of another client, or through a placeholder that may designate it (`clientRoles."{{app}}"`, listed with `(placeholder: may cite it)`); when Keycloak creates it (`... is created by Keycloak: the shell does not delete it`); when the realm is read-only; or when a file to write is not formatted (run [`realm format`](#realm-format) first). A client that does not exist is refused with exit code `2`.

The files are read again before writing: when they changed since the plan was shown, such as an edit made elsewhere before the answer, nothing is written and the command ends with exit code `2`: `The files of realm 'shop' changed since the plan was shown: nothing written, run the command again.`

## Roles

### `role create`

Creates a realm role or a client role.

| Option | Description |
|--------|-------------|
| `--client` | The id of the client owning the role; not given for a realm role |
| `--name` | The name, placeholders allowed |
| `--description` | The description |
| `--declare-type` | Confirm writing the first role of its place (the realm, or one client) |

When the realm has clients, the question `Role of` offers the realm or each client. The roles of the clients that Keycloak creates itself (`realm-management`, `account`...) are not edited by the shell; connected, the clients Keycloak created in the realm on the target are left out (see [Where the roles and clients of Keycloak come from](#where-the-roles-and-clients-of-keycloak-come-from)).

```text
> role create
? Role of
  1. The realm — a role every client can give (current)
  2. Client 'shop-web' — a role of this client
  Number:
? Name: customer
? Description
  Enter for none
  ❯ A person who buys on the shop
✔ Role 'customer' written to shop/30-roles.yaml
```

### `role edit <name>`

Edits the description of a role; the current one is proposed. Give `--client` for a client role. A role is not renamed (`--name` is refused): create a new role and update the groups.

### `role show <name> [--client <clientId>] [--full]`

Shows a role the same way: its position, its owner (`realm` or `client <clientId>`), its description, the other keys it writes and what cites it. Give `--client` for a client role. The sections, `--full` and the rule for secrets are those of `client show`.

```text
> role show manager --client shop-web
manager  30-roles.yaml:8
  Owner        client shop-web
  Description  Manages the shop
Used by:
  group /team  clientRoles."shop-web": manager  40-groups.yaml:3
  user alice   clientRoles."shop-web": manager  50-links.yaml:3
```

### `role list`

Lists the realm roles first, then the roles of each client: `customer  realm  30-roles.yaml:3`.

### `role delete <name> [--client <clientId>] [--apply]`

Deletes a realm role, or with `--client` a role of a client, in the same way as [`client delete`](#client-delete-clientid---apply): the plan, the question `Delete these elements?`, `--apply`, the refusals and the connected dry run are the same. The plan lists the role and each citation removed: groups and users that have it, composite roles that include it.

```text
> role delete manager --client shop-web
Will be deleted:
  role manager of client shop-web         30-roles.yaml:8
  /team  clientRoles."shop-web": manager  40-groups.yaml:3
  alice  clientRoles."shop-web": manager  50-links.yaml:3
⚠ The roles of client 'shop-web' stay declared (roles.client."shop-web": []): at the next import, Keycloak keeps no role of client 'shop-web' missing from the files.
Delete these elements? [y/N]: y
✔ Role 'manager' of client 'shop-web' deleted: 3 files written
```

A role or a client created by Keycloak is refused.

## Groups

### `group create`

| Option | Description |
|--------|-------------|
| `--name` | The name, placeholders allowed; it cannot contain `/` |
| `--parent` | The path of the parent group, such as `/team`; not given for a top-level group |
| `--realm-roles` | The realm roles to give, separated by commas; `none` for no role |
| `--client-roles` | The client roles to give as `client/role`, separated by commas; `none` for no role |
| `--declare-type` | Confirm writing the first group of the realm |

When groups exist, the question `Parent group` offers `None` (a top-level group) or each group by its path. Roles are chosen in a numbered list, with the numbers separated by commas. The list shows the roles defined in the realm files first, then the ones Keycloak creates, marked `(Keycloak)`: connected, those of the realm on the target (see [Where the roles and clients of Keycloak come from](#where-the-roles-and-clients-of-keycloak-come-from)). The shell only gives a role it knows: a role that exists nowhere (neither in the files nor in Keycloak) is refused with `Role 'x' is neither defined in the realm files nor created by Keycloak`, before any rule runs. The rule `group.defined-roles` checks the groups written by hand, when the realm is opened; disabling it does not allow `group create` to give an unknown role.

```text
> group create
? Name: customers
? Parent group
  1. None — a top-level group (current)
  2. /team — a subgroup of this group
  Number:
? Roles
  1. customer — realm
  2. offline_access — realm (Keycloak)
  Numbers
  Enter for none
  ❯ 1
✔ Group '/customers' written to shop/40-groups.yaml
```

#### Where the roles and clients of Keycloak come from

The roles and clients Keycloak creates in every realm (`offline_access`, `default-roles-<realm>`, `realm-management` and its roles, `account`...) are not in the realm files, except `default-roles-<realm>`, which `realm create` writes in `30-roles`. The shell takes them from:

- **the target**, when the shell is connected and a realm is opened: the roles and clients of that realm on the target that the import never deletes (see below). The name of the realm is its `realm` key, rendered with the values the session knows, `KCC_VAR_<name>` or the default value of the placeholder; nothing is asked. They are read once, when a question or a rule first needs them, and kept until `connect`, `disconnect`, `realm open`, `realm create`, `realm extract` or a `realm import` that applied changes. This way a version of Keycloak with roles of its own, or with no reference realm shipped in the tool, is offered what it really has;
- **the reference realm** of the Keycloak version of the tool, offline, connected without an opened realm, or when the target has no such realm yet (it is created at the first import).

Connected, what is read is what the import never deletes: the clients Keycloak creates and all their roles, the default roles of the realm (`offline_access`, `uma_authorization`, `default-roles-<realm>`), and the roles with a translated `${role_…}` description. A role added by hand to `realm-management` is therefore offered too: the import protects it, as it protects the client. Any other role or client made by hand in the console is never offered, and the rule `group.defined-roles` does not accept it: declare it in the realm files. When the name of the realm in the files has a placeholder, `default-roles-<realm>` is neither offered nor accepted, as offline: rendered for one target, it would be wrong on the others. When the target cannot be read (Keycloak unreachable, a refusal, a name of the realm whose variable has no value), the shell uses the reference realm and says it once, without any value, in the output of the next command that prints one (`realm open`, `realm extract`, `role create`, `group create`, `group edit`); a command that prints nothing of its own uses the reference realm without saying it:

```text
Keycloak built-in roles and clients read from the reference realm: Keycloak unreachable
```

The command goes on. The mark `(Keycloak)` is only shown in the choices; it is never written in the files.

### `group edit <path>`

Edits the roles of a group, given by its path such as `/team/admins`; the current roles are proposed, and `--realm-roles` and `--client-roles` replace the current ones. A group is not renamed or moved (`--name` and `--parent` are refused), because its members would lose it at the next import.

### `group show <path> [--full]`

Shows a group, given by its path such as `/team/leads`: its position, path, roles, sub-groups, the other keys it writes and what cites it. The citations of a sub-group are not those of its parent: `group show /team` does not list the users of `/team/leads`. The sections, `--full` and the rule for secrets are those of `client show`.

```text
> group show /team
/team  40-groups.yaml:3
  Path          /team
  Realm roles   customer
  Client roles  shop-web/manager
  Sub-groups    /team/leads
Used by:
  user alice  groups: /team  50-links.yaml:3
```

### `group list`

Lists the groups as a tree, with their roles and place:

```text
team  [realm: customer]  40-groups.yaml:2
  admins  [shop-web: manager]  40-groups.yaml:6
```

### `group delete <path> [--apply]`

Deletes a group given by its path, such as `/team/leads`, with its sub-groups, in the same way as [`client delete`](#client-delete-clientid---apply). The plan lists the group, each sub-group and the citations removed (users that are members, for example).

```text
> group delete /team --apply
Will be deleted:
  group /team            40-groups.yaml:3
  sub-group /team/leads  40-groups.yaml:10
  alice  groups: /team   50-links.yaml:3
⚠ The groups stay declared (groups: []): at the next import, Keycloak keeps no group missing from the files.
✔ Group '/team' deleted: 2 files written
```

## Variables

### `variables list`

Lists the placeholders of the opened realm with their default value and the files that use them. These are the values to give at import with `import.mustache.variables.*` (see [Templating with Mustache](../advanced/templating.md)), or to [`realm dry-run` and `realm import`](#the-values-of-the-variables) in the shell.

```text
> variables list
env  default: dev  00-realm.yaml
shopSecret  no default  20-clients.yaml
```

`defaults differ: a, b` shows a variable that is given different default values in different places.

## Rules

### `rules list`

Lists the rules in force, one per line (identifier, element, severity, message), then the rules the organisation switched off, with their reason. It needs no opened realm. See [Rules](../advanced/shell-rules.md).

```text
> rules list
client.spa.pkce  client  required  A front-end application must use PKCE with S256: the browser cannot keep a secret.
client.redirect-uris.no-wildcard  client  required  A redirect URI '*' lets any site receive the tokens. List the application's URIs.
client.unique-identifier  client  required  Another client of the realm already has this clientId.
role.unique-identifier  role  required  Another role of the realm (or of the same client) already has this name.
group.unique-identifier  group  required  Another group of the realm already has this path.
group.defined-roles  group  required  A group gives a role that is defined neither in the realm files nor by Keycloak.
```

The last four rules are built into the tool and written in Java: they keep identifiers unique and the roles of a group defined. They can be disabled like any other rule.

### `rules check`

Lists every rule finding of the opened realm, each marked `(fixable)` when the shell can deduce the correction from the rule, or `(by hand)` when it cannot. It needs an opened realm (exit code `2` without one), reads the files only, writes nothing, and ends with code `0` even when `[required]` findings remain. The disabled rules come first, as in `realm open`; a value written with a placeholder is not judged and is listed under `Not checked (placeholders):`. See [Checking a realm](../advanced/shell-rules.md#checking-a-realm).

```text
> rules check
Rule findings:
  realm
    [required] realm.brute-force (fixable): Turn the brute force protection on: without it, passwords can be guessed.
    [required] realm.default-scopes.no-offline-or-web-origins (fixable): Write the default client scopes of the realm without offline_access and web-origins: otherwise Keycloak gives them to every new client.
    [advice] realm.password-policy (fixable): Require passwords of at least 12 characters with upper and lower case letters, digits and special characters, different from the username, the email and the last 3 passwords.
    [advice] realm.refresh-token-rotation (fixable): Revoke refresh tokens on use: a stolen refresh token then works at most once.
    [advice] realm.offline-session-lifespan (fixable): Bound the lifespan of offline sessions: otherwise an offline token never expires.
    [advice] realm.events (fixable): Record login and admin events, to investigate an incident.
6 findings: 6 fixable, 0 by hand
```

An element of a client, role or group is shown as `  <file>:<line> <identifier>`, once per copy when it is written in a common file and in an environment file. The last line counts the findings (`1 finding: ...` for one); `No rule finding` replaces the list when there is none.

### `rules fix`

Writes the fixes of the rule findings of the opened realm. It needs an opened realm (exit code `2` without one). It computes the fixes of the `(fixable)` findings of [`rules check`](#rules-check), shows them, asks which ones to write, writes them into the files, evaluates the rules again and says what is still to fix. See [Fixing a realm](../advanced/shell-rules.md#fixing-a-realm).

| Option | Meaning |
|---|---|
| `--severity required\|advice` | Only the findings of this severity (any other value: exit code `2`) |
| `--rule <id>` | Only this rule; repeat the option or separate the identifiers with commas. An identifier that is not a rule in force: exit code `2` |
| `--apply` | Write every fix without asking |

The filters apply to the fixes and to the findings left by hand. A fix is a line `<identifier>  <key>: <before> -> <after>  (<rule>)`: `(absent)` is a key that is not written yet, `(removed)` a key that goes away, a list is shown `[a, b]`, an object `(object)`, and a secret value `(hidden)`. `  type: custom -> spa` ends the line of a client whose type changes, and `  in 20-clients.yaml, 20-clients.qua.yaml` the line of a fix written in several files, or of a fix of one copy when another copy of the element has a different fix.

```text
> rules fix --apply
Fixes:
  realm          bruteForceProtected: (absent) -> true  (realm.brute-force)
  realm          revokeRefreshToken: (absent) -> true  (realm.refresh-token-rotation)
  legacy-portal  implicitFlowEnabled: true -> false  (client.implicit-flow.off)  type: custom -> spa
  legacy-portal  fullScopeAllowed: (absent) -> false  (client.full-scope.off)
To fix by hand:
  legacy-portal  [required] client.redirect-uris.no-wildcard: A redirect URI '*' lets any site receive the tokens. List the application's URIs.
✔ 4 fixes written to 00-realm.yaml, 20-clients.yaml
  Still to fix: 2 (rules check for the details)
```

Without `--apply`, a terminal session asks `Fixes to apply`, a checklist with every fix checked: Space unchecks one, Enter writes the ones left checked (outside a terminal the choices are numbered). When no fix is left checked, the command says `Nothing written`; when there is nothing to fix, `Nothing to fix`, followed by the findings left by hand. After the write, `Still to fix: <n>` counts every finding that remains (the filters are ignored), or `  Nothing left to fix`.

In a [script](../getting-started/shell-basics.md#script-mode) nothing is asked: without `--apply` the plan is shown, then `Nothing written: run again with --apply` (exit code `0`); with `--apply` the fixes are written.

A fix that changes the type of an application writes only what it says: the defaults of the new type are not added in the same pass, a second `rules fix` proposes them. The same goes for a rule that applies only once another is fixed (`realm.brute-force.failure-factor` after `realm.brute-force`).

| Refusal (nothing written) | Exit code |
|---|---|
| Unknown rule, unknown severity, no opened realm | `2` |
| The realm is read-only | `2` |
| A file to write is not in the layout of the shell (`realm format` is proposed) | `2` |
| A file changed since the plan was computed | `2` |

## Connecting to Keycloak

These commands link the shell to a Keycloak server declared in `kcc-targets.yaml`. They need no opened realm. See [Connecting to Keycloak](../advanced/shell-connected-mode.md#targets) for the file and the environment variables.

### `connect <target>`

Opens a connection to the named target and checks it with a first call, which reads the version of Keycloak. The password of the user (or the secret of the client, for the `client_credentials` grant) is read from `KCC_<TARGET>_PASSWORD` (or `KCC_<TARGET>_SECRET`) when that variable is set, and asked without echo otherwise. The name of the target is written in upper case and `-` becomes `_`: the target `my-dev` reads `KCC_MY_DEV_PASSWORD`.

```text
kcc> connect dev
? Secret of client 'kcc-dev' (or KCC_DEV_SECRET):
✔ Connected to dev (https://keycloak.dev.example.org, Keycloak 26.5.3)
kcc@dev>
```

The shell holds one connection at a time. Connecting to another target opens the new connection first and closes the previous one only when the new one is open: if the new connection fails, the previous one stays. The connection is closed when the shell exits. The secret is never printed, logged or written.

| Failure | Exit code |
|---------|-----------|
| Unknown target, invalid `kcc-targets.yaml`, or a secret missing in [script mode](../getting-started/shell-basics.md#script-mode) | `2` |
| Keycloak cannot be reached (no connection within `connect-timeout`) or does not answer | `3` |
| Keycloak refuses the login (wrong password or secret, disabled account or client) | `4` |

### `disconnect`

Closes the connection to the current target.

```text
kcc@dev> disconnect
✔ Disconnected from dev
kcc> disconnect
Not connected: use 'connect <target>'
```

### `target list`

Lists the targets of `kcc-targets.yaml` in the order of the file: the name, the URL and the grant type, then `(connected)` for the target the shell is connected to.

```text
kcc> target list
local  http://localhost:8080  password
dev  https://keycloak.dev.example.org  client_credentials  (connected)
```

Without a file, it says `No target in kcc-targets.yaml`.

## Extracting a realm of the target

### `realm extract <realm>`

Reads a realm of the connected target and writes it to a new realm folder, ready to import, then opens it. The command is refused (exit code `2`) when the root of the shell is the folder of a single realm: start the shell on its parent folder. It is the way to bring a realm made by hand in the admin console under the files: extract it, commit the folder, then change it with the shell.

| Option | Meaning |
|--------|---------|
| `--folder <folder>` | The folder to write. Default: the name of the realm. The same checks as [`realm create`](#realm-create): a plain name, and no existing folder, even with another case |
| `--format yaml\|json` | The format of the files. Default: `yaml` |
| `--with-users` | Extract the users too (see below) |

```text
kcc@dev> realm extract shop
✔ Realm 'shop' extracted to shop/: 00-realm.yaml, 20-clients.yaml, 30-roles.yaml, 40-groups.yaml
Variables to give at import: googleClientSecret, smtpPassword
(client secrets read from dev and kept for this session)
Default realm role 'offline_access' was deleted in Keycloak: an import may bring it back
✔ Realm 'shop' opened (2 clients, 2 roles, 2 groups)
kcc:shop@dev> realm dry-run --var googleClientSecret=... --var smtpPassword=...
Dry run of 'shop' on dev (https://keycloak.dev.example.org)
Realm 'shop': 0 change(s)
  (not compared: smtpServer.password of Realm settings 'shop', Keycloak hides it)
  (not compared: config.clientSecret of Identity provider 'google', Keycloak hides it)
Dry run: no change pending.
```

What is written:

- The whole realm, read with the partial export of the admin API (groups, roles and clients included), then [normalized](../advanced/normalization.md) against the reference realm of the version of the target (or the closest reference version): what Keycloak sets by default is left out, and a type that holds only defaults is not written. The user profile is written when it differs from the one Keycloak gives a new realm. The attributes of the realm (where Keycloak keeps settings such as the frontend URL, OTP reuse, CIBA or PAR) are written whole, because the import replaces them whole; the attributes former versions of keycloak-config-cli kept are left out. Custom key providers are not written: Keycloak owns the keys of a realm.
- The files of the [standard layout](../advanced/shell-realm-layouts.md#the-standard-layout) (`00-realm`, `20-clients`, `30-roles`, `40-groups`, `50-links`), each with the `realm` key, in the chosen format; the folder is written whole or not at all.
- No secret value: each secret becomes a [placeholder](../advanced/templating.md) whose name follows the rule of the shell (camel case, separators removed), with a suffix `2`, `3`… when two secrets would have the same name:

| Secret | Variable |
|--------|----------|
| Secret of a confidential client | `{{<clientId>Secret}}`: `shop` gives `{{shopSecret}}`, `my-api` gives `{{myApiSecret}}` |
| Secret of an identity provider (`config.clientSecret`) | `{{<alias>ClientSecret}}`: `google` gives `{{googleClientSecret}}` |
| SMTP password (`smtpServer.password`) | `{{smtpPassword}}` |
| Other secret of the SMTP server: an entry Keycloak hides (it answers `**********`), or whose name holds `secret`, `password`, `privateKey` or `apiKey` | `{{smtp<Key>}}`: `authTokenClientSecret` gives `{{smtpAuthTokenClientSecret}}` |
| Other secret of an identity provider configuration, found the same way | `{{<alias><Key>}}`: `google` and `clientAssertionKey` give `{{googleClientAssertionKey}}` |
| Secret of an authenticator config (reCAPTCHA `secret`, `api.key`...), which Keycloak gives in clear, found the same way | `{{<config alias><Key>}}`: `captcha` and `secret` give `{{captchaSecret}}` |
| Bind credential of a component (`config.bindCredential`, LDAP) | `{{<component name>BindCredential}}` |
| Private key of a SAML client (`saml.signing.private.key`, `saml.encryption.private.key`), which Keycloak gives in clear | `{{<clientId>SigningPrivateKey}}`, `{{<clientId>EncryptionPrivateKey}}` |

The SMTP server, the configuration of an identity provider and the configuration of an authenticator are replaced whole by the import, so every secret in them becomes a variable. The previous secret a rotation keeps on a client (`client.secret.rotated`) is never written, with a warning. Elsewhere (the configuration of a component, the attributes of a client), the import keeps the entries a file does not declare: a value Keycloak hides there is not written, and the command says so: `<field> of <element> is hidden by Keycloak and was not extracted`. A secret kept in the vault of Keycloak (`${vault.<name>}`) is written as it is.

**The secrets of the clients are kept for the session.** Keycloak gives back the current secret of a confidential client: right after writing the files, the command reads them and keeps them in the memory of the session, under the name of their variable, as if they had been given with `--var`. They are never written nor shown, and they are forgotten, like any value, when the realm or the target changes or when the shell exits. So `Variables to give at import` lists only the other variables, the ones Keycloak never gives back (identity providers, SMTP, LDAP): give them to `realm dry-run` or `realm import` with `--var`, `KCC_VAR_<name>`, or the question. When the secrets of the clients cannot be read, the files stay written and the realm opened, and the command prints `The client secrets could not be read from <target>: give them at import`; they are then listed with the other variables.

**Users.** Without `--with-users`, no user is written. With it, the users are read with their `username`, `enabled`, `email`, `emailVerified`, `firstName`, `lastName`, `attributes`, `requiredActions`, realm roles, client roles and groups; never an identifier, a date, a password or any other credential. The users from a directory (`federationLink`) and the service accounts are left out, and the command prints `<n> users from a directory or service accounts not extracted`. Remember that the import never deletes a user.

The normalization warnings are printed too, such as `Default realm role 'offline_access' was deleted in Keycloak: an import may bring it back`. The extraction does not check the [rules](../advanced/shell-rules.md); opening the realm then reports the findings, as `realm open` does.

Right after the extraction, on the same target, `realm dry-run` with the listed variables given their current value announces `Dry run: no change pending.`, with the hidden secrets noted as not compared (see [Secrets Keycloak hides](../advanced/ci-and-dry-run.md#secrets-keycloak-hides)). The known exceptions:

- A realm with a user profile of its own. The import manages the user profile only when the realm declares the attribute `userProfileEnabled`, so the extraction writes it with the other realm attributes; on a realm made by hand, which does not have that attribute, the first dry run shows one change, `~ Realm settings '<realm>' (attributes)`. Once imported, the attribute exists and the next dry runs show no change. On a Keycloak version without a reference user profile (only `26.5.3` has one), the user profile is always written, with the same first change.
- An identity provider created without a first broker login flow (through the admin API; the admin console sets one): the first dry run shows `~ Identity provider '<alias>' (firstBrokerLoginFlowAlias)`, the import setting the flow of Keycloak, `first broker login`.
- The secrets Keycloak hides are not compared: see [Secrets Keycloak hides](../advanced/ci-and-dry-run.md#secrets-keycloak-hides).
- A client with Authorization Services was once listed as an update, `~ Client authorization '<clientId>'`, without a cause found; usually it is not (see the limits of the [dry run](../advanced/ci-and-dry-run.md#limits)).

These exceptions, and the other limits of the connected mode, are gathered in [Known limits](../advanced/shell-connected-mode.md#known-limits).

| Failure | Exit code |
|---------|-----------|
| Not connected (`Not connected: use 'connect <target>'`), an invalid folder name, an existing folder, or an unknown format: Keycloak is not called and nothing is written | `2` |
| Keycloak cannot be reached or does not answer in time: nothing is written | `3` |
| The target has no such realm (`Realm '<realm>' not found on <target>: check the name of the realm in the Keycloak console of the target`), or Keycloak refuses the account of the target: nothing is written | `4` |

## Importing the opened realm

These commands import the opened realm on the connected target: they need an opened realm (`No realm opened: use 'realm open <folder>'`) and a connection (`Not connected: use 'connect <target>'`), both with exit code `2`. The files imported are the ones the command-line import would read with `import.files.locations=<folder of the realm>`: hidden files are skipped, the files are read in name order, and the import runs with the default import options (`import.validate`, `import.behaviors.*`), which the shell does not let change. As with the command-line import, what the files of the realm no longer declare is deleted from Keycloak.

| Option | Meaning |
|--------|---------|
| `--var <name>=<value>` | The value of a variable of the realm; repeat the option for each variable. The value may contain `=`. An option with an empty name or without `=` fails with `Invalid --var: write it as name=value, for example --var shopUrl=https://shop.example.org` and exit code `2`; the message holds nothing of the option, and a script echoes it as `--var ***` |

### The values of the variables

Each [placeholder](../advanced/templating.md) of the realm takes its value from, in this order:

1. the `--var <name>=<value>` option of the command;
2. the value the session remembers (see below), including the secrets of the clients [`realm extract`](#realm-extract-realm) read;
3. the environment variable `KCC_VAR_<name>`, with the name as written in the placeholder (`{{shopSecret}}` reads `KCC_VAR_shopSecret`);
4. the default value written in the placeholder, `{{name:default}}`, when every placeholder of the variable gives one: a variable used once without a default needs a value, which then applies to every placeholder;
5. otherwise the question `Value of '<name>'`, asked without echo when the name contains `secret` or `password` (any case).

In [script mode](../getting-started/shell-basics.md#script-mode) nothing can be asked: a variable without a value fails with `Variable '<name>' has no value: give it with --var <name>=… or KCC_VAR_<name>` and exit code `2`, before anything is sent to Keycloak.

The session remembers the values given with `--var` and the answers to the questions, in memory only, so that `realm import` after `realm dry-run` does not ask again. They are forgotten by `realm open`, `realm create`, `realm extract` (which then keeps the secrets of the clients it read, see [`realm extract`](#realm-extract-realm)), `connect`, `disconnect` and when the shell exits. A value is never printed or written, except in the comparison of a [`diff`](#comparing-with-the-target), which prints the values it compares but never a secret: the plan names the changed fields, never their values, and a script prints `--var <name>=***` when it echoes its commands. It is not logged either, at the default level nor with `DEBUG` or `TRACE` logging: the shell keeps at `INFO` the loggers that would show it (the command parser of Spring Shell, and the logging of the rendered import files and of the compared resources). The HTTP wire log (`logging.level.http=debug`) is the exception: it shows the requests sent to Keycloak, values included, as for the command-line import. A file that is no longer valid once its variables are rendered is named with the line and the column, or the path of the value, never with its content.

### The files of an environment

When the shell runs with `import.environment.variable` (`--import.environment.variable=env`), `realm dry-run` and `realm import` keep only the files of the environment, as the command-line import does, and print a `Skipped for environment '<env>': <file> (environment '<fileEnv>')` line for each file left out, after their first line. The value of the environment comes from `--var`, the session, `KCC_VAR_<variable>`, then a question, never from the default value of a placeholder; an empty value is no value. The other commands see every file. See [Environment-Specific Files](../advanced/environment-files.md#in-the-shell).

### `realm dry-run`

Shows what importing the opened realm would change on the connected target, without writing anything: a realm that does not exist yet is not created. The report is the one of the command-line [dry run](../advanced/ci-and-dry-run.md): `+` for a creation, `~` for an update with its changed fields, `-` for a deletion.

```text
kcc:shop@dev> realm dry-run --var shopSecret=...
Dry run of 'shop' on dev (https://keycloak.dev.example.org)
Realm 'shop': 2 change(s)
  + Client 'shop-web'
  ~ Client 'shop-api' (redirectUris)
Dry run: 2 change(s) pending.
```

In script mode the command ends with exit code `10` when changes are pending, `0` otherwise. In a `shell.script`, the code `10` does not stop the script: the script goes on, and ends with `10` when no command failed and a dry run found changes. In an interactive session, pending changes are not an error.

### The first declaration on a connected target

When `client create`, `role create` or `group create` is about to write the first client, realm role, role of a client or group of the realm (see [Files](../getting-started/shell-basics.md#the-first-declaration-of-a-type)), a connected shell runs a dry run of the files with the new element on the target, writing nothing, and its confirmation lists what the next import would delete there:

```text
kcc:shop@dev> group create --name team --realm-roles none --client-roles none
? At the next import, these groups of Keycloak missing from the files will be deleted on dev (2): /legacy, /old. Confirm? [y/N]:
```

- Only the deletions of the type are listed: the clients for a client, the realm roles for a realm role, the roles of that client for a client role, the groups for a group. They are the ones `realm dry-run` shows right after: what the import never deletes (the clients and roles Keycloak creates, the protected resources) is not listed. At most 10 names are shown, followed by `and <m> more`.
- When nothing would be deleted now: `No groups of Keycloak would be deleted on dev now, but at each import the groups missing from the files will be. Confirm?`.
- The dry run uses only the values the session already knows, for the variables of the files and of the new element: the session (a value given earlier with `--var`), then `KCC_VAR_<name>`, then the default value of the placeholder. Nothing is asked and nothing is remembered. When it cannot run, the general warning is shown with the reason, such as `(dry run on dev not possible: variable 'shopSecret' has no value)`; the other reasons are `Keycloak unreachable`, `Keycloak refused the dry run`, `a file is invalid` and `the dry run failed`. A value is never shown.
- In a script, without `--declare-type`, the command fails with exit code `2` and the same text followed by `In a script, add --declare-type.`; with `--declare-type`, the list is printed for information and the element is written.
- The dry run runs only for the first element of a type, once per command. Offline, the general warning is unchanged.
- A realm created by `realm create` already declares its realm roles (the default role, in `30-roles`), so `role create` asks nothing and lists nothing for them: run `realm dry-run` to see which realm roles of the target the next import would delete.

### `realm import`

Imports the opened realm on the connected target. The command first computes the changes, as `realm dry-run` does, and shows them. With no change, it prints `Nothing to import` and writes nothing. Otherwise it asks `Apply these <n> change(s) to <target>?` (default: no), then applies the same rendered files.

| Option | Meaning |
|--------|---------|
| `--var <name>=<value>` | As for `realm dry-run` |
| `--apply` | Apply the changes without asking |

```text
kcc:shop@dev> realm import
Import of 'shop' on dev (https://keycloak.dev.example.org)
? Value of 'shopSecret':
Realm 'shop': 1 change(s)
  + Client 'shop-web'
? Apply these 1 change(s) to dev? [y/N]: y
✔ Realm 'shop' imported on dev: 1 change(s) applied
```

Answering no prints `Nothing written`. In a script, where nothing answers, the question takes its default: nothing is written, the command ends with `Nothing written: run again with --apply` and exit code `0`.

| Failure | Exit code |
|---------|-----------|
| No opened realm, no connection, an invalid `--var`, a variable without value in script mode, or a file that is not a valid import file | `2` |
| Keycloak cannot be reached or does not answer in time | `3` |
| Keycloak refuses the account of the target, or an operation of the import (missing rights) | `4` |

## Comparing with the target

These commands compare an element of the opened realm with the same element on the connected target, and print what differs. They write nothing, neither in the files nor in Keycloak, and they end with exit code `0` when the comparison is made, whatever it finds: they inform, they do not check. They need an opened realm (`No realm opened: use 'realm open <folder>'`) and a connection (`Not connected: use 'connect <target>'`), both with exit code `2`. Use them to find what was changed by hand in the admin console, and how to write it in the files.

| Command | Compares |
|---------|----------|
| `client diff <clientId>` | A client, by its `clientId` |
| `role diff <name> [--client <clientId>]` | A realm role, or with `--client` a role of that client |
| `group diff <path>` | A group, by its path: `/staff`, or `/staff/admins` for a sub-group |
| `realm diff` | The settings of the realm: the keys of its realm file (`00-realm`), without the clients, roles, groups and users, nor the keys of `50-links` |

| Option | Meaning |
|--------|---------|
| `--var <name>=<value>` | The value of a variable of the realm; repeat the option for each variable. Written as for [`realm dry-run`](#importing-the-opened-realm) |

The element is named as in the files. An identifier written with a placeholder (`{{env}}-shop`) can be given as written or as rendered (`dev-shop`): its rendered value is looked for in Keycloak. The realm read on the target is the `realm` key of the files, rendered the same way. An element the files do not hold fails with `Client 'x' is not in the files of '<folder>'`, one the target does not have with `Client 'x' is not on <target>` (`Role 'x'`, `Role 'x' of client 'y'`, `Group '/a/b'` for the others), both with exit code `2`.

```text
kcc:shop@dev> client diff shop
Client 'shop' on dev, compared with the files of 'shop':
In Keycloak, not in the files:
  frontchannelLogout: true
In the files, not in Keycloak:
  attributes."pkce.code.challenge.method": S256
Different:
  protocolMappers: different
  redirectUris: files [https://shop.example.org/*] | Keycloak [http://localhost:3000/*, https://shop.example.org/*]
Not compared:
  secret (a secret)
```

With nothing to list, the command prints the first line, then `✔ No difference`.

### The sections

The keys are written as in the files, with the dotted paths of the [rules](../advanced/shell-rules.md) (`attributes."post.logout.redirect.uris"`), and sorted in each section; an empty section is not printed. The realm is read once from the target, as two documents: the raw one, Keycloak's defaults included, and the one [`realm extract`](#realm-extract-realm) would write, where they are left out.

- **In Keycloak, not in the files**: a key Keycloak has, and that `realm extract` would write, missing from the files. Write it in the files to keep it: the import keeps a key the files do not declare, except an attribute of the realm, of a role or of a group (`attributes."x"`) when the files declare attributes for it, since declared attributes replace the current ones whole: such a listed attribute is deleted by the next import unless it is written. The attributes of the realm equal to those Keycloak gives a new realm, the default `protocol` of a client (`openid-connect`), and the default and optional client scopes of a client when they are those the realm gives to the clients of its protocol, are left out, although `realm extract` writes them. A key Keycloak derives is listed: the `webOrigins` it sets from the redirect URIs of a client created without any, for instance.
- **In the files, not in Keycloak**: a key of the files Keycloak does not have; the next import writes it.
- **Different**: a key on both sides with another value, the files first. A key of the files equal to the value Keycloak has is not listed, even when it is a default (`publicClient: false`, `enabled: true`). A flow of a client (`publicClient`, `standardFlowEnabled`...) is compared only when the files write it. `clientRole` and `composite` of a role, which Keycloak derives, are not compared.
- **Not compared**: a key whose value cannot be compared, with the reason (see below).

A value is written on one line, as in YAML. The lists Keycloak keeps without order (`redirectUris`, `webOrigins`, `defaultClientScopes`, `optionalClientScopes`, `realmRoles`, `clientRoles.<clientId>`, the composites of a role, the default client scopes, event listeners, event types and locales of the realm) are compared without order. A list of objects (`protocolMappers`, and in `realm diff` the flows, client scopes, identity providers, components...) or an object the rules do not flatten is compared as a whole, keys sorted, and printed `different` or `(block)`, never its content. When each object of the list has a name, an alias or a client id (and a protocol, `openid-connect` when it is not written), the list is compared object by object, as the keys are: an object only Keycloak has, and that `realm extract` would not write (a built-in flow, a default client scope), is left out, as a default is, and a reordered list is no difference. An object on both sides, and an object the rules do not flatten, are compared on what the files write in them: a field Keycloak fills on its own (`consentRequired` of a protocol mapper, `trustEmail` of an identity provider, `userSetupAllowed` of a step of a flow) is not compared when the files do not write it, and a change made in the console to such a field is not reported either. A step added to or removed from a list inside an object is a difference. In `realm diff`, `attributes` and `smtpServer` are compared key by key.

### Secrets and variables

No secret is compared or shown, on either side. `Not compared` lists, with the reason `a secret`:

- the keys `realm extract` turns into variables: the secret of a client, the secrets of the SMTP server, of the configuration of an identity provider or of an authenticator, the private keys of a SAML client, and any key whose name ends with `secret`, `password`, `privateKey` or `apiKey`;
- any value of Keycloak that is a placeholder: the target is read as `realm extract` writes it, secrets replaced by placeholders.

A secret only Keycloak has is printed `<key>: (a secret)` under `In Keycloak, not in the files`. Inside a list of objects, a secret is left out of the comparison of the list.

The placeholders of the files take their value from `--var`, the session, `KCC_VAR_<name>`, then the default value of the placeholder. Nothing is asked, even in an interactive session, and nothing is remembered: a value given with `--var` serves this command only. A key whose placeholder has no value is not compared, `baseUrl (variable 'shopBase' has no value)`, and a list of objects holding one is not compared either. The value of a secret, and the value of a variable of a secret, are never printed; any other compared key is printed with its value, the value of the files rendered with the values of the variables.

| Failure | Exit code |
|---------|-----------|
| No opened realm, no connection, an invalid `--var`, an element missing from the files or from the target, or a realm name or an identifier whose placeholder has no value | `2` |
| Keycloak cannot be reached or does not answer in time | `3` |
| The target has no such realm (`Realm '<realm>' not found on <target>: check the 'realm' key of the files, or run 'realm import' to create it`), or Keycloak refuses the account of the target | `4` |
