# Groups

This page covers groups and subgroups, declared under the `groups` key of a realm file.

## A minimal example

```yaml
realm: my-realm
groups:
  - name: employees
  - name: contractors
```

## A typical example

```yaml
groups:
  - name: engineering
    attributes:
      department:
        - "Engineering"
    realmRoles:
      - employee
    subGroups:
      - name: backend
        realmRoles:
          - developer
        clientRoles:
          api-service:
            - admin
      - name: frontend
```

Subgroups nest to any depth. The path of `backend` is `/engineering/backend`. Each level has its own attributes and role mappings. The roles it references must exist (declared in the files, or already in Keycloak), and a client role needs its client. See [Roles](roles.md).

## What keycloak-config-cli does with groups

### Cleanup

When at least one import file of the realm has a `groups` key (even `groups: []`), the groups that no file declares are deleted. Without the key, groups are not touched. See [How it works](../../getting-started/how-it-works.md) and [Managed resources](../managed-resources.md).

Once the key is present, every group missing from the files is deleted. Leave the key out while groups are still managed elsewhere, or protect those groups with `protectedResources`. Before adding the key to a realm that has groups, run a [dry run](../../advanced/ci-and-dry-run.md) to see which groups would be deleted.

### Role mappings

Each declared group, including its subgroups, has exactly the role mappings the files give it:

- Realm roles mapped in Keycloak but absent from the files are removed from the group.
- Client roles mapped in Keycloak but absent from the files are removed from the group. If a client is absent from the `clientRoles` of the group, all its roles are removed from the group.

```yaml
groups:
  - name: developers
    realmRoles:
      - user
    clientRoles:
      my-api:
        - read
```

If Keycloak has the realm roles `user` and `admin`, `admin` is removed. If it has the roles `read` and `write` of `my-api`, `write` is removed. If it has roles of `old-client`, all of them are removed.

### Groups and subgroups

Top-level groups that no file declares are deleted, and so are the subgroups missing from a declared group, at every level of the hierarchy. With `dept-a` declared with `team-1` and `team-2`, an existing `/dept-a/team-3` is deleted.

Moving a group under another one creates a new group at the new path. The old group is deleted, because it is no longer declared at its old path.

### Protected groups

Groups matched by a `protectedResources` rule are never deleted:

```yaml
protectedResources:
  - rule: EQUALS
    matcher: external-admins
  - rule: PATTERN
    matcher: "ext-.*"
```

See [Protected resources](../../advanced/protected-resources.md).

## See also

- [Roles](roles.md)
- [Features](../features.md) and [Troubleshooting](../troubleshooting.md)
- Keycloak documentation: <https://www.keycloak.org/docs/latest/server_admin/>
