# keycloak-config-cli Documentation

keycloak-config-cli applies Keycloak configuration as code: realm files in YAML or JSON, kept in Git, applied through the admin API like `kubectl apply`. It also offers an interactive shell that writes those files for you.

New here? Follow **Get started** in order: it takes you from the installation to a first import, then to the shell. Everything else can wait until you need it.

## Get started

1. [Installation](getting-started/installation.md): download the JAR, or build it.
2. [Your First Import](getting-started/first-import.md): a local Keycloak, one realm file, a dry run, an import.
3. [How It Works](getting-started/how-it-works.md): the files are the only truth; what is created, updated, deleted, and never deleted.
4. [The Shell: the Basics](getting-started/shell-basics.md): write realm files with a guided editor.

## Going further

Importing:

- [Templating with Mustache](advanced/templating.md): one set of files for every environment, secrets from the environment.
- [Environment-Specific Files](advanced/environment-files.md): resources that exist in one environment only.
- [Protected Resources](advanced/protected-resources.md): keep what is managed elsewhere, and the resources Keycloak owns.
- [Dry Run and CI](advanced/ci-and-dry-run.md): the dry run report, a CI pipeline, the day-to-day workflow.
- [Normalization](advanced/normalization.md): turn an existing realm export into minimal files.

The shell:

- [The Connected Mode](advanced/shell-connected-mode.md): dry run and import on a development Keycloak, extract a realm made by hand, compare the files with the server.
- [Realm Files and Layouts](advanced/shell-realm-layouts.md): a single realm at the root, sub-folders, the standard files, `realm format`, placeholders.
- [Rules and Hardening](advanced/shell-rules.md): the built-in hardening rules, and the rules of your organisation.

Upgrading:

- [Migrating to 7.0.0](advanced/migration-7.md): from 6.x, the removed options and the new cleanup rule.

## Reference

- [Configuration Properties](reference/configuration.md): every property, its environment variable and default.
- Resource types: [Realms](reference/resources/realms.md), [Clients](reference/resources/clients.md), [Client Scopes](reference/resources/client-scopes.md), [Roles](reference/resources/roles.md), [Groups](reference/resources/groups.md), [Users](reference/resources/users.md), [Authentication Flows](reference/resources/authentication-flows.md), [Identity Providers](reference/resources/identity-providers.md).
- [Example: a Complete Realm](reference/example-realm.md).
- [Shell Commands](reference/shell-commands.md): every command of the shell, its questions and options.
- [Import Files and Patterns](reference/import-patterns.md): locations, patterns, several files and realms.
- [Managed Resources](reference/managed-resources.md): the types that are cleaned, and what is kept.
- [Supported Features](reference/features.md).
- [Exit Codes](reference/exit-codes.md).
- [Troubleshooting](reference/troubleshooting.md).
- [Red Hat SSO Compatibility](reference/rhsso-compatibility.md), [Skip Server Info](reference/skip-server-info.md).

## Requirements

Java 25 or higher, and Keycloak 26.x (built and tested against Keycloak 26.5.3).

## Contributing

- [CONTRIBUTING.md](../CONTRIBUTING.md): build, tests, conventions, pull requests.
- [AGENTS.md](../AGENTS.md): repository map, architecture rules, development workflow; the entry point for AI coding agents.
- [ARCHITECTURE.md](../ARCHITECTURE.md) and [`architecture/`](architecture/): architecture decisions, EPICs and implementation plans (in French).

Licensed under the Apache License 2.0.
