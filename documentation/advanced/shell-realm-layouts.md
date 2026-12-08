# Shell: Realm Files and Layouts

How the [shell](../getting-started/shell-basics.md) finds the realms under `shell.root`, which file it writes each element to, and how it keeps the files you wrote by hand readable. You need this page when your files do not follow the layout the shell creates: a single realm at the root, sub-folders, an existing export.

## What a realm file is

The shell reads a folder as a realm folder when it holds at least one file (`.json`, `.yaml` or `.yml`, not hidden) that declares a top-level `realm` key. The key is looked for without rendering the file, so a placeholder counts (`realm: "{{env}}-shop"`), and so does a file that cannot be read before rendering, as long as a `realm` line is found in its text. A file without `realm` (a `kcc-targets.yaml`, a notes file) is not a realm file: it is never loaded, formatted, reorganized, dry-run or imported as part of the realm.

A realm is opened by the name of its folder, not by its Keycloak name, which can contain variables. Every file of a realm has the same `realm` key, which merges them at import.

## Two layouts

`shell.root` is organised in one of two ways:

```text
realms/                    realms/
├── shop/                  ├── 00-realm.yaml
│   ├── 00-realm.yaml      ├── 20-clients.yaml
│   └── 20-clients.yaml    └── kcc-targets.yaml
├── hr/
│   └── 00-realm.yaml
└── bin/            (no realm file: not a realm)
```

- **One folder per realm** (left): each subfolder with a realm file is a realm. [`realm list`](../reference/shell-commands.md#realm-list) shows those only, and [`realm open`](../reference/shell-commands.md#realm-open-folder) refuses the others.
- **The root is the realm** (right): the root holds realm files, so it is the folder of a single realm. `realm list` shows the name of the root folder alone, and `realm open` and `shell.realm` accept that name or `.`. The prompt shows the name of the folder (`kcc:realms>`), and `kcc-targets.yaml` is read in that folder, next to the realm files. [`realm create`](../reference/shell-commands.md#realm-create) and [`realm extract`](../reference/shell-commands.md#realm-extract-realm) are refused with exit code `2`: `The root of the shell is the folder of the realm 'realms': start the shell on its parent folder to create or extract another realm`.

`realm list` and the detection of a realm folder look at the first level only. A root that holds realm files and realm folders is accepted: the realm folders are sub-folders of the realm of the root. A root with no realm file: `realm create` or `realm extract` makes the first one.

### The realm opened at start

Without `shell.realm`, the shell opens the realm when the folder leaves no doubt, and says so:

- the root is the folder of a single realm: opened in every mode, interactive or script, `Opened the realm folder 'realms': the root of the shell is the folder of a single realm`;
- the root holds one realm folder only: opened in an interactive session only (no `shell.command`, no `shell.script`), `Opened the realm folder 'shop': the only realm folder of the root`. A script keeps opening nothing by itself, so its commands do not depend on what the root happens to hold.

`shell.realm` has priority. The realm folder opened at the start, by `shell.realm` or automatically, is checked: it stops the launch (exit code `2`) when its files declare different realms. The command-line import (without `--run.operation=SHELL`) is not affected: it imports the folders you give it in `import.files.locations`.

## Sub-folders

A realm folder owns its sub-folders, at any depth: the realm files of `clients/` or `clients/web/` belong to the realm of the folder, and a file is named by its path in the realm folder, with `/` on every system (`clients/20-web.yaml`).

```text
shop/
├── 00-realm.yaml
├── clients/
│   ├── 20-web.yaml
│   └── 09-test.qua.yaml
└── roles/
    └── 30-roles.yaml
```

- The files are read in the order of the command-line import, the order of their path, and applied by dependencies anyway.
- Hidden files and folders (a name that starts with `.`) are not read, and neither is a sub-folder reached through a link (the command-line import with `**` does follow it, the shell does not).
- The files of one realm folder must all declare the same realm: otherwise the shell stops with exit code `2`, `The files of the realm folder 'shop' declare different realms: 'shop' (00-realm.yaml), 'other' (other/00-realm.yaml): keep the files of one realm per folder`.
- [`realm reorganize`](../reference/shell-commands.md#realm-reorganize) moves the files of the sub-folders to the standard files at the root of the realm folder, and removes a sub-folder left empty. A file of an environment is never moved.

## The standard layout

The shell puts new elements in the files below (it creates them when needed), and `realm reorganize` moves an existing realm to them.

| File | Content |
|------|---------|
| `00-realm` | The `realm` key and everything that is not listed below (settings, client scopes, authentication flows, and so on) |
| `20-clients` | `clients` |
| `30-roles` | `roles` (the realm roles and the roles of the clients) |
| `40-groups` | `groups` |
| `50-links` | `users`, `scopeMappings`, `clientScopeMappings`, `defaultGroups`, `identityProviderMappers` and `defaultRole` |

The numbers follow the order of the dependencies, which keeps the folder readable: the import merges the files of a realm and applies the changes in the order of their dependencies anyway (only the settings of the realm itself follow the order of the names, the last file that sets a key deciding). `50-links` comes last because its elements cite roles, groups and clients (a user with a role, a default group, a scope mapping on a client, an identity provider mapper that gives a role or a group, the default role of the realm and its composites).

A known limit: the `authorizationSettings` of a client (its resources, scopes and policies) stay in the client, in `20-clients`, but their policies may cite roles, groups or users defined in the later files. A realm that uses them may not import in this order: run a dry run after `realm reorganize` to check.

File names are compared without regard to case: `20-Clients.yaml` is the clients file and keeps its name.

### Which file gets a new element

The shell adapts to the organisation you already have. It reads every YAML and JSON file of the folder that declares the realm and remembers where each element comes from:

- an existing element is modified in its own file;
- a new element is added to the first file (in the order the files are read) that already declares its type, or else to the standard file above, which the shell creates at the root of the realm folder;
- a file of an environment (`09-test.qua.yaml`, see [Environment-Specific Files](environment-files.md)) is never the target of a new element, whatever it already declares: the element would exist in that environment only.

The format of the files (YAML or JSON) is chosen by `realm create`; an existing file keeps its own.

## `realm format`

The shell rewrites a file entirely when it changes an element. The first rewrite of a file written by hand can change its look (a comment above a list item moves into the item, a blank line disappears, a JSON list written on one line goes on several lines), and the look is then stable. `realm format` does that rewrite once, for every file of the opened realm, without changing the content, so that you can commit the change of look apart and get readable diffs afterwards.

```text
> realm format
✔ Formatted: 20-clients.yaml
✔ Formatted: 30-roles.yaml
```

Before the first change of a file that is not formatted, the shell stops with `Run 'realm format' first: <file>` (exit code `2` in a script). A raw export of Keycloak must go through `realm format` before [`realm reorganize`](../reference/shell-commands.md#realm-reorganize).

After that, a change only touches its own lines: comments, including the ones at the end of a line, the order of the keys, the style of the values, line endings and encoding are kept, and the keys the shell does not manage are left as they are.

## Placeholders

The shell reads and writes the source files, never the rendered ones, so the Mustache placeholders of [Templating with Mustache](templating.md) stay as they are written: `{{appUrl}}`, `{{appUrl:https://localhost}}`, or a mix such as `{{env}}-shop`. Any text answer can use them, and the shell checks their syntax. A value containing a placeholder is written between double quotes, so that the file stays valid JSON or YAML before rendering.

`variables list` shows the variables of the realm, with their default value and the files that use them: this is what to give at import with `import.mustache.variables.*`.

A placeholder written without quotes (a number or a boolean such as `enabled: {{{on}}}`) cannot be read before rendering. The whole realm is then read-only for the shell: the message gives the file and the line to fix, and the realm can still be imported.

A client secret is always a variable without a default value, never a value written in a file. Give its value at import.
