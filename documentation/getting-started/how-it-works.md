# How It Works

Like `kubectl apply` with manifests, keycloak-config-cli makes Keycloak match the import files: it creates what the files declare and Keycloak lacks, updates what differs, and deletes what the files no longer declare. This page explains that last part, the one to understand before pointing the tool at a realm that already holds data.

## What happens during an import

Every run does the same thing; there is no mode or strategy to choose.

1. **Read**: all the import files are read, rendered (when [Mustache templating](../advanced/templating.md) is enabled) and parsed before anything is changed in Keycloak. An invalid file (unreadable, unparsable, undefined template variable, invalid `protectedResources` regular expression) fails the import with exit code `2`, and Keycloak is left unchanged.
2. **Group**: the files that target the same realm are grouped; a resource defined twice with different content is rejected.
3. **Compare**: the declaration is compared with the current content of Keycloak. Nothing is stored between runs (no checksum, no cache, no state in Keycloak): every file is compared with Keycloak on every run.
4. **Apply**: what the files declare is created or updated, one change at a time: file after file, in the order of their names, and inside a file in the order of the dependencies.
5. **Clean**: what the files no longer declare is deleted, by the rule below.

Running the same import twice changes nothing the second time. Because Keycloak is compared on every run, a change made by hand in Keycloak to a declared resource is undone by the next import. A [dry run](first-import.md#3-preview-the-changes) (`--import.dry-run=true`) shows the changes, deletions included, without applying them.

## The cleanup rule

The rule is evaluated per realm, over all the import files of that realm.

**A declared type is cleaned.** A resource type is declared when at least one import file of the realm contains its key, even with an empty list. Every resource of that type that exists in Keycloak but that no file declares is deleted.

**An absent type is not touched.** A type whose key is absent from all the files of the realm is left as it is in Keycloak.

| Import files | Effect on groups |
|--------------|------------------|
| No `groups` key | No group is created, updated or deleted |
| `groups: []` | Every group is deleted (except protected ones) |
| `groups: [ {name: admins} ]` | `admins` is created or updated, every other group is deleted (except protected ones) |

**What a declared resource omits is removed.** Inside a declared resource, the files describe the whole resource:

- a group declared without role mappings loses the role mappings it has in Keycloak, and a subgroup missing from a declared group is deleted;
- the roles of a scope mapping are exactly the declared ones;
- the texts of a message bundle locale are exactly the declared ones.

Two exceptions: a component that declares at least one sub-component has exactly those, while a component that declares none keeps its own (such as the mappers Keycloak creates with an LDAP user storage); a client with `allowRemoteResourceManagement` (the Keycloak default) keeps the authorization resources the files do not declare, except the `Default Resource`.

Settings the files do not mention at all, such as a realm attribute absent from the import, keep their value.

There is no per-type mode and no option to turn deletion off: the former per-type properties under `import` (`managed.group`, `managed.client`, ...) no longer exist, and a configuration that still sets one fails at startup. The types that are cleaned are listed in [Managed Resources](../reference/managed-resources.md).

### An example

The files declare:

```yaml
groups:
  - name: department-a
    subGroups:
      - name: team-1
      - name: team-2
  - name: department-b
```

Keycloak has `/department-a` with `team-1`, `team-2` and `team-3`, `/department-b` and `/department-c`. The import deletes `/department-a/team-3` and `/department-c`.

Moving a group under another one is a deletion followed by a creation, not a move: the group gets a new identifier. Deleting a client removes everything attached to it in Keycloak: its roles, protocol mappers, authorization settings and service account. To stop managing a type, remove its key from all the files of the realm: its resources stay in Keycloak as they are, and later runs no longer touch them.

## What is never deleted

Three guarantees are fixed in the code. They have no option.

1. **Users.** Users are created and updated from the `users` key, but a user missing from the files is never deleted.
2. **Technical resources created by Keycloak.** Built-in clients, roles, client scopes, authentication flows, required actions, scope mappings and components are kept even when no file declares them. See [Protected Resources](../advanced/protected-resources.md#technical-resources) for the full list.
3. **Resources protected by `protectedResources`.** An import file can protect resources by name, whatever their type, for what is managed elsewhere:

```yaml
realm: my-realm
protectedResources:
  - rule: EQUALS
    matcher: legacy-app
  - rule: PATTERN
    matcher: "team-.*"
```

See [Protected Resources](../advanced/protected-resources.md).

## Several files for one realm

When several files target the same realm, the declared types and resources are the union of all the files. A resource declared in one file is not deleted because another file of the same realm does not mention it. But the files of a realm are applied one after the other, in the order of their names, and inside a file the changes follow the order of their dependencies (roles before the groups that give them, client scopes before the clients that use them). A file that cites a role, a group or a client scope must therefore come after the file that defines it, or define it itself; only the cleanup looks at all the files of the realm together.

With [environment-specific files](../advanced/environment-files.md), the union is taken over the files of the environment only. A type declared only in `20-clients.qua.yaml` is cleaned in `qua` but not in `prod`; declare it in a common file, with `clients: []` if needed, to have it cleaned everywhere.

## Bringing an existing realm under the files

Before adding the key of a type that already has resources in Keycloak:

1. Get the current configuration: [extract the realm with the shell](../advanced/shell-connected-mode.md#extracting-a-realm), or export it and [normalize](../advanced/normalization.md) the export.
2. Compare it with your files, and add the missing resources, or protect them.
3. Run a dry run and check the deletions it reports.

Leave out the keys of the types managed elsewhere (by hand, by another tool): keycloak-config-cli does not touch them. When a type is declared but some of its resources are managed elsewhere, protect them with `protectedResources` instead of leaving the type out.

## The three operations

What the tool does is chosen with `run.operation`:

| Operation | What it does |
|---|---|
| `IMPORT` (default) | Applies the import files to Keycloak, as described on this page |
| `NORMALIZE` | Turns realm exports of Keycloak into minimal import files, see [Normalization](../advanced/normalization.md) |
| `SHELL` | Starts the guided editor of realm files, see [The Shell: the Basics](shell-basics.md) |

## Next

[The Shell: the Basics](shell-basics.md), or the topics of [Going further](../README.md#going-further) when you need them.
