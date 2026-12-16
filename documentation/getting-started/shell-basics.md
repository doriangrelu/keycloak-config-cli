# The Shell: the Basics

The shell is a guided editor for realm files. It asks questions, explains the choices, and writes the clients, roles and groups of a realm in files you import as they are with keycloak-config-cli. You do not need to know the export format of Keycloak: the shell translates your answers into the right keys, and applies [rules](../advanced/shell-rules.md) that keep the result safe (PKCE for a front-end application, no `*` redirect URI...). It works offline, and you can still edit the files by hand.

## Starting the shell

```bash
java -jar keycloak-config-cli.jar --run.operation=SHELL --shell.root=./realms
```

`shell.root` is the folder that holds one folder per realm (the working directory by default). Without `shell.command` and `shell.script`, an interactive session starts: questions are asked on the console and an invalid answer is asked again.

| Property | Environment Variable | Default | Description |
|----------|---------------------|---------|-------------|
| `run.operation` | `RUN_OPERATION` | `IMPORT` | Set to `SHELL` to start the shell |
| `shell.root` | `SHELL_ROOT` | `.` | Folder holding one folder per realm, or the files of a single realm, see [Realm files and layouts](../advanced/shell-realm-layouts.md#two-layouts) |
| `shell.realm` | `SHELL_REALM` | - | Folder of a realm to open before the first command (`.` or its name for a single-realm root) |
| `shell.target` | `SHELL_TARGET` | - | Target of `kcc-targets.yaml` to connect to before the first command, see [the connected mode](../advanced/shell-connected-mode.md) |
| `shell.command` | `SHELL_COMMAND` | - | One command to run, then exit |
| `shell.script` | `SHELL_SCRIPT` | - | File of commands to run in one session, then exit |
| `shell.rules` | `SHELL_RULES` | - | File of the rules of your organisation, see [Rules](../advanced/shell-rules.md#the-rules-of-your-organisation) |

## A session

A session works on one realm at a time. `realm open <folder>` or `realm create` opens a realm; the other commands work on it. `realm list` and `rules list` need no open realm.

```text
> realm create
? Folder of the realm: shop
? Name of the realm (default: shop): {{env}}-shop
...
✔ Realm 'shop' created: shop/00-realm.yaml
> client create
> role create
> group create
> client list
shop-api  api  20-clients.yaml:2
shop-web  spa  20-clients.yaml:9
> client show shop-web
shop-web  20-clients.yaml:9
  Type           Single-page application
  ...
> variables list
env  no default  00-realm.yaml
```

The shell writes one folder per realm, one file per resource type:

```text
realms/
└── shop/
    ├── 00-realm.yaml     the realm key and its settings
    ├── 20-clients.yaml   the clients
    ├── 30-roles.yaml     the realm roles and the roles of the clients
    └── 40-groups.yaml    the groups
```

| To ... | Command |
|---|---|
| list, open, create a realm | `realm list`, `realm open <folder>`, `realm create` |
| see what the realm holds, its settings and what breaks a rule | `realm show` |
| add, change, list, show clients | `client create`, `client edit <clientId>`, `client list`, `client show <clientId>` |
| the same for roles and groups | `role create/edit <name>/list/show <name>`, `group create/edit <path>/list/show <path>` |
| list the placeholders to give at import | `variables list` |
| see the rules in force, every finding of the realm, and fix them | `rules list`, `rules check`, `rules fix` |
| rewrite the files once in the layout of the shell | `realm format` |
| move the elements to the standard files | `realm reorganize` (a raw export goes through `realm format` first) |

Every command, its questions and options are in [Shell Commands](../reference/shell-commands.md). `realm open` reports the elements that break a rule, by file and line.

Import the result as any realm, see [Your First Import](first-import.md). When it holds placeholders, as `{{env}}-shop` above, turn templating on and give each variable a value, or the import fails with exit code `2`: `--import.mustache.enabled=true --import.mustache.variables.env=dev`, or `KCC_VAR_env=dev` in the environment. `variables list` shows the variables to give; see [Templating with Mustache](../advanced/templating.md).

### Answering a question

- type the answer and press Enter;
- a proposal is written `(default: shop)` after the question: press Enter to take it;
- an optional answer has a grey help line under the question, and is typed on the next line after `❯`: Enter keeps the default, or gives nothing when there is none, and `-` gives nothing;
- in a numbered list, answer with the number (several numbers separated by commas when the question allows it); in a terminal, the list is chosen with the arrow keys instead, see [Keyboard](#keyboard).

Every text answer accepts a value, a Mustache placeholder (`{{appUrl}}`) or a mix (`{{env}}-shop`), see [Placeholders](../advanced/shell-realm-layouts.md#placeholders).

### The first declaration of a type

The import deletes what the files no longer declare, for each resource type the files declare (see [How It Works](how-it-works.md)). If a realm declares no group yet and the shell writes the first one, the next import deletes all the other groups of Keycloak. Offline, the shell cannot know what Keycloak contains.

So when a command is about to declare a type for the first time, the shell says it and asks for a confirmation, defaulting to no:

```text
? At the next import, all the groups of Keycloak missing from the files will be deleted. Run a dry run first, then confirm. [y/N]:
```

In a script there is no one to ask: the command fails with exit code `2` unless you add `--declare-type`. The same applies to the clients, to the realm roles, and to the roles of each client (the import cleans the roles of each client separately). A realm created by `realm create` declares its realm roles from the start (the default role, in `30-roles`), so `role create` there asks nothing for the realm roles, while the clients, the groups and the roles of each client still ask. For the clients, the groups and the roles of each client, the confirmation is asked for a realm created by the shell too, since the shell cannot know whether the realm already exists in Keycloak. For an existing realm, run a [dry run](first-import.md) before the import. Connected to a target, the confirmation lists what the next import would delete there: see [The first declaration on a connected target](../reference/shell-commands.md#the-first-declaration-on-a-connected-target).

A deletion keeps the type declared too. `client delete`, `role delete` and `group delete` never remove the key of a type (`clients`, `groups`, `roles.realm`): deleting the last element leaves an empty list (`clients: []`) and a `⚠` line says that, at the next import, Keycloak keeps no element of that type missing from the files. See [`client delete`](../reference/shell-commands.md#client-delete-clientid---apply).

## Keyboard

In a terminal (Windows Terminal, Git Bash, a Linux or macOS terminal), the shell reads the keyboard itself and a choice is made with the arrow keys instead of a number:

| Key | Effect |
|-----|--------|
| Up, Down | Move in the list |
| Space | Check or uncheck an option, in a question that accepts several |
| Letters | Filter a list of more than 8 options; Backspace removes a letter |
| Enter | Confirm the choice |
| Escape, twice | In a list, abandon the command (`Command cancelled.`) |
| Ctrl+C | In a question or a list, abandon the command (`Command cancelled.`), the shell goes on; at the prompt, clear the line |
| Ctrl+D | At the prompt, quit the shell; in a list or in a question not yet answered, abandon the command |

At start, abandoning the secret of `shell.target` with Ctrl+C or Ctrl+D ends the launch with exit code `2`, as when no secret can be read.

The commands typed at the prompt are kept in a history for the session, in memory only: Up and Down at the prompt bring them back, and nothing typed in answer to a question is ever kept. Accented and other non-ASCII characters can be typed and are written in the encoding of the terminal.

Git Bash runs the shell directly, without `winpty`: `java -jar keycloak-config-cli.jar --run.operation=SHELL --shell.root=<folder>`.

Without a terminal (input piped from another command or read from a file, as in [script mode](#script-mode)), nothing changes: a choice is a numbered list, answered with the number.

## Colours

In an interactive session on a terminal, the shell colours its output and leaves a blank line before each question and around the result of each command. Colours help to read; they never carry the meaning alone, since the symbols and the words are always written.

| Element | Colour |
|---------|--------|
| Success `✔`, creation `+` of a dry run or an import, "In the files, not in Keycloak" of a diff | Green |
| Warning `⚠`, update `~`, `[advice]`, "Different" of a diff | Yellow |
| Error `✖`, deletion `-`, `[required]`, "In Keycloak, not in the files" | Red |
| The opened realm in the prompt | Cyan |
| The connected target in the prompt | Magenta |
| The selected item of a list, the names of clients, roles and groups, the commands and options of `help` | Bold cyan |
| Titles (the question, `Realm 'x': n change(s)`, sections, the groups and sections of `help`) | Bold |
| Help, explanations, defaults, file and line, `Not compared`, the types and `[Optional]` of `help` | Grey |
| `[Mandatory]` in the help of a command | Yellow |

`help` lists the commands group by group, each group after a blank line; `help <command>` shows the help of one command. Their text is the one of Spring Shell; `<command> --help` writes the same help without colours.

The symbols are `✔`, `⚠`, `✖` and `❯` in an interactive session (JLine writes Unicode, also to a Windows console). The output of the launcher (scripts, `shell.command`, start-up messages) that is not UTF-8 (a console in a legacy code page) gets `OK`, `!`, `X` and `>` instead, so a message is never written with `?` or damaged characters.

Colours are off, with the same text, symbols and exit codes:

- when `NO_COLOR` is defined and not empty (`NO_COLOR=1 java -jar keycloak-config-cli.jar --run.operation=SHELL ...`), see [configuration](../reference/configuration.md#run-properties);
- in [script mode](#script-mode) (`shell.command`, `shell.script`), where the output is also compact, without blank lines, and holds no escape sequence, so a log or a CI report stays readable;
- when the output is redirected to a file or a pipe, or the terminal is `dumb`.

The command-line import and normalization never write colours either.

An error shows `✖ <message>` in red in an interactive session, and still `Unable to run command <command> : <message>` in any session that is not a JLine terminal (a `dumb` terminal, piped input); in script mode the message is written as it is. Abandoning a command with Ctrl+C writes `Command cancelled.` in grey.

```text
kcc:shop> client create

? Client id (default: shop-web):
...
✔ Client 'shop-web' written to shop/20-clients.yaml
  Set by the rules: fullScopeAllowed = false

kcc:shop> client edit unknown

✖ Client 'unknown' does not exist: 'client list' shows the clients of the realm
```

## Script mode

For a script or a CI pipeline the shell never waits for an answer. Give the answers as options of the command: a question that is not answered takes its proposal, and fails with exit code `2` when it has none.

Open a realm and run one command:

```bash
java -jar keycloak-config-cli.jar --run.operation=SHELL --shell.root=./realms \
  --shell.realm=shop \
  --shell.command="client create --id=shop-web --type=spa --url=https://shop.example.com --declare-type"
```

Run a file of commands in one session, one command per line:

```bash
java -jar keycloak-config-cli.jar --run.operation=SHELL --shell.root=./realms \
  --shell.script=create-shop.kcc
```

The path of `shell.script` is relative to the working directory, not to `shell.root`.

```text
# create-shop.kcc
realm create --folder=shop --realm=shop --format=yaml
role create --name=customer --declare-type
client create --id=shop-web --type=spa --url=https://shop.example.com --declare-type
group create --name=customers --realm-roles=customer --declare-type
```

Empty lines and lines starting with `#` are ignored. Each command is printed after `> ` before its result. The first command that fails stops the script with its exit code and the line, for example `Stopped at line 3: client create ...`; a `realm dry-run` that finds changes (code `10`) is not a failure and does not stop it. The values of `--var` options are printed as `***`. The commands run in one session, so `realm create` opens the realm for the next ones, and `shell.realm` can open an existing one first. A line that has run stays written when a later line fails: nothing is rolled back.

`shell.command` and `shell.script` cannot be used together. A `shell.script` file that does not exist fails with exit code `2` before any command runs; a file with no command prints `No command in <file>` and succeeds.

Use `--declare-type` the first time a script writes an element of a type: see [The first declaration of a type](#the-first-declaration-of-a-type).

## Exit codes

`0` on success, `2` for an invalid use or configuration (a missing answer in script mode, an unknown command or element, a change refused by the rules...), `3` and `4` when Keycloak cannot be reached or refuses, `10` when a `realm dry-run` finds pending changes in script mode. The full list is in [Exit Codes](../reference/exit-codes.md#in-the-shell).

## Going further

- [Shell Commands](../reference/shell-commands.md): every command, its questions and options, with examples of output.
- [The connected mode](../advanced/shell-connected-mode.md): dry run and import on a development Keycloak, extract a realm made by hand, compare the files with the server.
- [Realm files and layouts](../advanced/shell-realm-layouts.md): a single realm at the root, sub-folders, the standard files, `realm format`, placeholders.
- [Rules and hardening](../advanced/shell-rules.md): the built-in hardening rules, and the rules of your organisation.
