# Roles

This page covers realm roles and client roles, declared under the `roles` key of a realm file (`roles.realm` and `roles.client`).

## A minimal example

```yaml
realm: my-realm
roles:
  realm:
    - name: admin
    - name: user
```

## A typical example

```yaml
realm: my-realm
roles:
  realm:
    - name: viewer
    - name: editor
    - name: content-manager
      description: "Full content management"
      attributes:
        level:
          - "manager"
      composite: true
      composites:
        realm:
          - viewer
          - editor
        client:
          realm-management:
            - manage-users
  client:
    my-api:
      - name: read
        description: "Can read resources"
      - name: admin
        composite: true
        composites:
          client:
            my-api:
              - read
```

Client roles are grouped by the `clientId` of their client. A composite lists the roles it includes in `composites.realm` (realm roles) and `composites.client.<clientId>` (client roles).

## What keycloak-config-cli does with roles

### Cleanup

When at least one import file of the realm declares realm roles (`roles.realm`) or the roles of a client (`roles.client`), the roles of that kind that no file declares are deleted. Without the key, they are not touched. See [How it works](../../getting-started/how-it-works.md) and [Managed resources](../managed-resources.md).

### Protected roles

The roles Keycloak creates are never deleted: `offline_access`, `uma_authorization`, `default-roles-<realm>`, and the client roles of the built-in clients (for example `manage-account` of `account`). See the [full list](../../advanced/protected-resources.md#technical-resources).

Roles matched by a `protectedResources` rule are never deleted either. See [Protected resources](../../advanced/protected-resources.md).

### References and order

A composite, a group or a user can only reference roles that exist, and a client role needs its client. Inside a file the changes follow the order of their dependencies; across files, the files of a realm are applied in the order of their names, so a file that cites a role comes after the file that defines it. A reference to a role or a client that no file declares and that Keycloak does not have fails the import.

### Default Roles

Keycloak gives every new user the default role of the realm, a composite role named `default-roles-<realm>` (the realm name in lower case).

The import does not apply the top-level `defaultRole` key of a realm export: it is ignored. To set what the default role contains, write the role under `roles.realm`, under its own name:

```yaml
realm: my-realm
roles:
  realm:
    - name: default-roles-my-realm
      description: "${role_default-roles}"
      composites:
        realm:
          - user
        client:
          account:
            - view-profile
            - manage-account
```

The composites are replaced per part: `realm` for the realm roles and `client` for the client roles. A part that the entry does not write is left as it is in Keycloak, and an empty list (`realm: []`) removes all the composites of that part. A new realm has `offline_access` and `uma_authorization` in the realm part: write `realm: []` (or a list without them) to remove them, as the shell rule [`realm.default-roles.no-offline-access`](../../advanced/shell-rules.md#the-default-role-of-the-realm) advises.

### Assigning roles

Roles are assigned from the groups (`realmRoles`, `clientRoles`, see [Groups](groups.md)) and from the users. A declared group has exactly the role mappings the files give it.

## See also

- [Groups](groups.md)
- [Features](../features.md) and [Troubleshooting](../troubleshooting.md)
- Keycloak documentation: <https://www.keycloak.org/docs/latest/server_admin/>
