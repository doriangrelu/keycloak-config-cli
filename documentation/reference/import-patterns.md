# Import Files and Patterns

`import.files.locations` (environment variable `IMPORT_FILES_LOCATIONS`) lists the import files: files, Ant-style patterns or URLs, several separated by commas, resolved with Spring's `PathMatchingResourcePatternResolver`. The files are YAML or JSON, in the export format of Keycloak.

## Patterns

| Pattern | Description |
|---------|-------------|
| `?` | Matches one character |
| `*` | Matches zero or more characters |
| `**` | Matches zero or more directories in a path |
| `{label:regex}` | Matches a regex pattern |

| Example | Description |
|---------|-------------|
| `realm.json` | Single file from current directory |
| `realm.yaml,clients.yaml,groups.yaml` | Several files |
| `'/config/*'` | Every file of a directory (a directory name alone matches no file) |
| `path/*.json` | All `.json` files in `path/` directory |
| `path/realm_?.json` | Files matching `realm_X.json` (single char) |
| `path/**/a*.json` | Recursively find files starting with `a` |
| `realm-config/**/*.yaml` | The folder of a realm and all its sub-folders. The command-line import reads every file matched, while the shell keeps only the files that declare `realm` (the targets file `kcc-targets.yaml` is not a realm file): name the extension, as the archetype does |
| `path/{filename:[abc]+}.json` | Files matching regex pattern |
| `https://example.com/realm.json` | Load from URL |
| `https://user:password@example.com/realm.json` | URL with basic auth |
| `zip:file:path/file.zip!/*` | All files from zip archive |
| `zip:file:path/file.zip!/**/*.yaml` | Recursively from zip archive |

Quote a pattern on the command line so that your shell does not expand it. Excluded files (`import.files.excludes`) and hidden files (`import.files.include-hidden-files`) are described in [Configuration Properties](configuration.md).

## Several files, several realms

Every file names its realm with the `realm` key; one file holds one realm. Keep one folder per realm and give each folder to `import.files.locations`:

```text
config/
├── realm-a/
│   ├── 00-realm.yaml
│   ├── 20-clients.yaml
│   └── 30-roles.yaml
└── realm-b/
    ├── 00-realm.yaml
    └── 20-clients.yaml
```

```bash
--import.files.locations='/config/realm-a/*,/config/realm-b/*'
```

The files of a location are read in alphabetical order. Then the files of a realm are applied one after the other, in the order of their names, and inside a file the changes follow the order of their dependencies (roles before the groups that give them, client scopes before the clients that use them). A file that cites a role, a group or a client scope must therefore come after the file that defines it, or define it itself; only the cleanup looks at all the files of the realm together. Numeric prefixes (`00-realm`, `20-clients`, `30-roles`, `40-groups`) keep that order.

- A type declared in one file of the realm is cleaned over all the files of the realm: a group declared in another file of the same realm is not deleted.
- A resource defined twice with different content in the files of a realm is rejected (exit code `2`).
- The settings of the realm itself (the top-level keys) are applied file by file in name order: the last file that sets a key decides.
- A file of one environment only is described in [Environment-Specific Files](../advanced/environment-files.md).

## Errors

Every file is read and parsed before anything is changed, so an invalid file changes nothing in Keycloak. A reference to a missing resource (a role, client, group or client scope that neither the files nor Keycloak have) fails the import with exit code `2`. The import stops on the first error, and the exit code tells what kind of error it was: see [Exit Codes](exit-codes.md).

With `keycloak.availability-check.enabled=true`, keycloak-config-cli waits for Keycloak to be available before importing (up to `keycloak.availability-check.timeout`).
