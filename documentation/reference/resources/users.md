# Users

This page covers the users of a realm, declared under the `users` key. Users are the one resource type the import never deletes.

> The `{{...}}` placeholders in the examples are [Mustache variables](../../advanced/templating.md): run the import with `--import.mustache.enabled=true` and give each value with `--import.mustache.variables.<name>=...`, so that no password is written in the files.

## A minimal example

```yaml
users:
  - username: john.doe
    enabled: true
    email: john.doe@example.com
    firstName: John
    lastName: Doe
```

## A typical example

```yaml
users:
  - username: john.doe
    enabled: true
    email: john.doe@example.com
    emailVerified: true
    firstName: John
    lastName: Doe
    credentials:
      - type: password
        value: "{{johnInitialPassword}}"
        temporary: true # forces a password change at first login
    attributes:
      department:
        - "Engineering"
    realmRoles:
      - user
    clientRoles:
      my-api:
        - read
        - write
    groups:
      - /employees
      - /engineering/backend
    requiredActions:
      - UPDATE_PASSWORD
```

- Attribute values are always lists.
- Groups are written with their full path, starting with `/`.
- Required actions are Keycloak aliases such as `UPDATE_PASSWORD`, `VERIFY_EMAIL`, `UPDATE_PROFILE`, `CONFIGURE_TOTP` or `terms_and_conditions`.

## What keycloak-config-cli does with users

### Users are never deleted

A user missing from the import files stays in Keycloak, even when the `users` key is present. To deactivate a user, declare it with `enabled: false`. See [how it works](../../getting-started/how-it-works.md).

### Passwords and secrets

Never write a real password in a file: use a Mustache placeholder, as in the examples.

To set a password only while the user is created, give the credential the user label `initial`. The password is then not applied again on later imports. See [User - Initial Password](../features.md#user---initial-password).

```yaml
credentials:
  - type: password
    userLabel: initial
    value: "{{initialPassword}}"
```

### References: groups and roles must exist

Roles and groups a user refers to must exist in the realm, from the files or already in Keycloak. The import creates roles and groups before the users that use them. A group is referenced by its full path (`/engineering/backend`), a client role under the `clientId` of its client.

### Service account users

Keycloak creates the service account user of a client that has `serviceAccountsEnabled`. Declare it in `users` only to give it roles, with `serviceAccountClientId`:

```yaml
clients:
  - clientId: my-service
    serviceAccountsEnabled: true
    publicClient: false

users:
  - username: service-account-my-service
    serviceAccountClientId: my-service
    realmRoles:
      - service-role
    clientRoles:
      realm-management:
        - view-users
```

### Federated identities

A user can be linked to an identity provider declared in the realm:

```yaml
users:
  - username: google.user
    enabled: true
    federatedIdentities:
      - identityProvider: google
        userId: "google-user-id-123"
        userName: "user@example.com"
```

### Managing users apart from the realm

Because users are never deleted, you can keep them in separate files, or leave them to user federation or self-registration for real environments.

## See also

- [Keycloak server administration guide](https://www.keycloak.org/docs/latest/server_admin/)
- [How it works](../../getting-started/how-it-works.md)
- [Templating](../../advanced/templating.md)
- [Features](../features.md)
